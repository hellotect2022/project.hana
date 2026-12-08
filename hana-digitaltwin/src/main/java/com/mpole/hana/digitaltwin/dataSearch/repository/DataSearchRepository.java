package com.mpole.hana.digitaltwin.dataSearch.repository;

import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchAlarmEventResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchDeviceResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchHistoryResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchSopTemplateResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 데이터 검색 화면 전용 읽기 SQL (2026-11-30).
 *
 * <pre>
 *   장비 목록  systemIds → tbl_device_system_category.category_id → tbl_device (활성만)
 *             층 = tbl_device_placement → tbl_unity_loc_zone → tbl_unity_loc_floor (배치 없으면 null)
 *   값 이력    tbl_device_value_history.points(JSONB 배열)를 jsonb_array_elements 로 태그별 행으로 펼침
 * </pre>
 *
 * <p>선택 필터(floorId·keyword)는 SQL 을 조건부로 붙인다 — {@code :p IS NULL OR …} 형태는
 * PostgreSQL 이 null 파라미터 타입을 추론하지 못해 실패하는 일이 있어서다.</p>
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class DataSearchRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    // ── 장비 목록 ─────────────────────────────────────────────

    private static final String DEVICE_FROM = """
              FROM tbl_device d
              JOIN tbl_device_category c        ON c.category_id = d.category_id
              LEFT JOIN tbl_device_placement p  ON p.device_id   = d.device_id
              LEFT JOIN tbl_unity_loc_zone z    ON z.zone_id     = p.unity_zone_id
              LEFT JOIN tbl_unity_loc_floor f   ON f.floor_id    = z.floor_id
             WHERE d.active = true
               AND EXISTS (SELECT 1 FROM tbl_device_system_category m
                            WHERE m.category_id = d.category_id
                              AND m.system_id IN (:systemIds))
            """;

    public List<DataSearchDeviceResponse> findDevices(Collection<Long> systemIds, Long floorId, String keyword,
                                                      int limit, long offset) {
        MapSqlParameterSource params = deviceParams(systemIds, floorId, keyword)
                .addValue("limit", limit)
                .addValue("offset", offset);
        String sql = """
                SELECT d.device_id, d.device_name, d.device_display_name,
                       c.category_id, c.category_name, f.floor_id, f.floor_name
                """ + DEVICE_FROM + deviceFilters(floorId, keyword) + """
                 ORDER BY f.sort_order NULLS LAST, d.device_display_name NULLS LAST, d.device_name, d.device_id
                 LIMIT :limit OFFSET :offset
                """;
        return jdbc.query(sql, params, (rs, i) -> new DataSearchDeviceResponse(
                rs.getLong("device_id"),
                rs.getString("device_name"),
                rs.getString("device_display_name"),
                rs.getLong("category_id"),
                rs.getString("category_name"),
                rs.getObject("floor_id", Long.class),
                rs.getString("floor_name")
        ));
    }

    public long countDevices(Collection<Long> systemIds, Long floorId, String keyword) {
        String sql = "SELECT count(*) " + DEVICE_FROM + deviceFilters(floorId, keyword);
        Long n = jdbc.queryForObject(sql, deviceParams(systemIds, floorId, keyword), Long.class);
        return n != null ? n : 0L;
    }

    private static String deviceFilters(Long floorId, String keyword) {
        StringBuilder sb = new StringBuilder();
        if (floorId != null) {
            sb.append("   AND f.floor_id = :floorId\n");
        }
        if (keyword != null) {
            sb.append("   AND (d.device_name ILIKE :keyword ESCAPE '\\' OR d.device_display_name ILIKE :keyword ESCAPE '\\')\n");
        }
        return sb.toString();
    }

    private static MapSqlParameterSource deviceParams(Collection<Long> systemIds, Long floorId, String keyword) {
        MapSqlParameterSource params = new MapSqlParameterSource("systemIds", systemIds);
        if (floorId != null) params.addValue("floorId", floorId);
        if (keyword != null) params.addValue("keyword", "%" + escapeLike(keyword) + "%");
        return params;
    }

    /** LIKE 와일드카드(% _)와 이스케이프 문자(\) 자체를 글자 그대로 검색되게 한다. */
    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // ── 값 이력 (태그별 행) ──────────────────────────────────

    private static final String HISTORY_WHERE = """
             WHERE h.device_id IN (:deviceIds)
               AND h.created_at >= :from
               AND h.created_at <  :toExclusive
            """;

    public List<DataSearchHistoryResponse> findHistoryRows(Collection<Long> deviceIds, OffsetDateTime from,
                                                           OffsetDateTime to, int limit, long offset) {
        MapSqlParameterSource params = historyParams(deviceIds, from, to)
                .addValue("limit", limit)
                .addValue("offset", offset);
        String sql = """
                SELECT h.created_at, h.device_id, d.device_name, d.device_display_name,
                       c.category_name, f.floor_name, h.trigger_type,
                       e.pt->>'tagName'          AS tag_name,
                       e.pt->>'pointDisplayName' AS point_display_name,
                       e.pt->>'valueRaw'         AS value_raw,
                       e.pt->>'unit'             AS unit,
                       e.pt->>'updateDatetime'   AS value_updated_at
                  FROM tbl_device_value_history h
                  JOIN tbl_device d                 ON d.device_id   = h.device_id
                  LEFT JOIN tbl_device_category c   ON c.category_id = d.category_id
                  LEFT JOIN tbl_device_placement p  ON p.device_id   = d.device_id
                  LEFT JOIN tbl_unity_loc_zone z    ON z.zone_id     = p.unity_zone_id
                  LEFT JOIN tbl_unity_loc_floor f   ON f.floor_id    = z.floor_id
                 CROSS JOIN LATERAL jsonb_array_elements(COALESCE(h.points, '[]'::jsonb)) WITH ORDINALITY AS e(pt, ord)
                """ + HISTORY_WHERE + """
                 ORDER BY h.created_at DESC, d.device_name, h.device_id, e.ord
                 LIMIT :limit OFFSET :offset
                """;
        return jdbc.query(sql, params, (rs, i) -> new DataSearchHistoryResponse(
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getLong("device_id"),
                rs.getString("device_name"),
                rs.getString("device_display_name"),
                rs.getString("category_name"),
                rs.getString("floor_name"),
                rs.getString("trigger_type"),
                rs.getString("tag_name"),
                rs.getString("point_display_name"),
                rs.getString("value_raw"),
                rs.getString("unit"),
                rs.getString("value_updated_at")
        ));
    }

    /** 펼친 행 수 = 스냅샷마다 points 배열 길이의 합. 행을 실제로 펼치지 않고 센다. */
    public long countHistoryRows(Collection<Long> deviceIds, OffsetDateTime from, OffsetDateTime to) {
        String sql = """
                SELECT COALESCE(SUM(jsonb_array_length(COALESCE(h.points, '[]'::jsonb))), 0)
                  FROM tbl_device_value_history h
                """ + HISTORY_WHERE;
        Long n = jdbc.queryForObject(sql, historyParams(deviceIds, from, to), Long.class);
        return n != null ? n : 0L;
    }

    // ── 알람 이벤트 (SOP·모의 제외) ─────────────────────────

    /**
     * 시스템타입 표시는 LATERAL 로 1개만 고른다(정렬 순서가 앞선 시스템) — 지열·태양광 카테고리는 기계제어·신재생에너지
     * 두 시스템에 매핑돼 있어 그냥 조인하면 행이 중복된다. 필터는 EXISTS 라 어느 시스템으로 골라도 잡힌다.
     */
    private static final String ALARM_FROM = """
              FROM tbl_event e
              LEFT JOIN tbl_device d            ON d.device_id   = e.device_id
              LEFT JOIN tbl_device_placement p  ON p.device_id   = d.device_id
              LEFT JOIN tbl_unity_loc_zone z    ON z.zone_id     = p.unity_zone_id
              LEFT JOIN tbl_unity_loc_floor f   ON f.floor_id    = z.floor_id
              LEFT JOIN LATERAL (
                    SELECT s.system_id, s.system_name
                      FROM tbl_device_system_category m
                      JOIN tbl_device_system s ON s.system_id = m.system_id
                     WHERE m.category_id = d.category_id
                     ORDER BY s.sort_order, s.system_id
                     LIMIT 1
              ) sys ON TRUE
             WHERE e.sop_enabled = false
               AND e.simulated   = false
               AND e.occurred_at >= :from
               AND e.occurred_at <  :toExclusive
            """;

    public List<DataSearchAlarmEventResponse> findAlarmEvents(AlarmEventFilter filter, int limit, long offset) {
        MapSqlParameterSource params = alarmParams(filter)
                .addValue("limit", limit)
                .addValue("offset", offset);
        String sql = """
                SELECT e.event_id, e.occurred_at, sys.system_id, sys.system_name,
                       d.device_id, d.device_name, d.device_display_name,
                       f.floor_name, z.zone_name,
                       e.rule_name, e.event_code, e.level, e.acked_at
                """ + ALARM_FROM + alarmFilters(filter) + """
                 ORDER BY e.occurred_at DESC, e.event_id DESC
                 LIMIT :limit OFFSET :offset
                """;
        return jdbc.query(sql, params, (rs, i) -> {
            OffsetDateTime ackedAt = rs.getObject("acked_at", OffsetDateTime.class);
            return new DataSearchAlarmEventResponse(
                    rs.getObject("event_id", UUID.class),
                    rs.getObject("occurred_at", OffsetDateTime.class),
                    rs.getObject("system_id", Long.class),
                    rs.getString("system_name"),
                    rs.getObject("device_id", Long.class),
                    rs.getString("device_name"),
                    rs.getString("device_display_name"),
                    rs.getString("floor_name"),
                    rs.getString("zone_name"),
                    rs.getString("rule_name"),
                    rs.getString("event_code"),
                    rs.getString("level"),
                    ackedAt,
                    ackedAt != null
            );
        });
    }

    public long countAlarmEvents(AlarmEventFilter filter) {
        String sql = "SELECT count(*) " + ALARM_FROM + alarmFilters(filter);
        Long n = jdbc.queryForObject(sql, alarmParams(filter), Long.class);
        return n != null ? n : 0L;
    }

    /** 알람 이벤트 조회 필터 — systemIds 가 비었거나 null 이면 전체, 나머지도 null 이면 미적용. */
    public record AlarmEventFilter(Collection<Long> systemIds, Long floorId, String keyword, Boolean completed,
                                   OffsetDateTime from, OffsetDateTime toExclusive) {
    }

    private static String alarmFilters(AlarmEventFilter f) {
        StringBuilder sb = new StringBuilder();
        if (f.systemIds() != null && !f.systemIds().isEmpty()) {
            sb.append("""
                       AND EXISTS (SELECT 1 FROM tbl_device_system_category m2
                                    WHERE m2.category_id = d.category_id
                                      AND m2.system_id IN (:systemIds))
                    """);
        }
        if (f.floorId() != null) {
            sb.append("   AND f.floor_id = :floorId\n");
        }
        if (f.keyword() != null) {
            sb.append("   AND (d.device_name ILIKE :keyword ESCAPE '\\' OR d.device_display_name ILIKE :keyword ESCAPE '\\'")
              .append(" OR f.floor_name ILIKE :keyword ESCAPE '\\' OR z.zone_name ILIKE :keyword ESCAPE '\\')\n");
        }
        if (f.completed() != null) {
            sb.append(f.completed() ? "   AND e.acked_at IS NOT NULL\n" : "   AND e.acked_at IS NULL\n");
        }
        return sb.toString();
    }

    private static MapSqlParameterSource alarmParams(AlarmEventFilter f) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", f.from())
                .addValue("toExclusive", f.toExclusive());
        if (f.systemIds() != null && !f.systemIds().isEmpty()) params.addValue("systemIds", f.systemIds());
        if (f.floorId() != null) params.addValue("floorId", f.floorId());
        if (f.keyword() != null) params.addValue("keyword", "%" + escapeLike(f.keyword()) + "%");
        return params;
    }

    // ── SOP 이벤트 (모의 포함) ──────────────────────────────

    /** SOP 상황 버튼 — 활성 + STEP 1개 이상 템플릿. 정렬 컬럼이 없어 template_id 순. */
    public List<DataSearchSopTemplateResponse> findSopTemplates() {
        String sql = """
                SELECT t.template_id, t.template_code, t.template_name, jsonb_array_length(t.body->'steps') AS step_count
                  FROM tbl_sop_template t
                 WHERE t.active = true
                   AND jsonb_typeof(t.body->'steps') = 'array'
                   AND jsonb_array_length(t.body->'steps') > 0
                 ORDER BY t.template_id
                """;
        return jdbc.query(sql, new MapSqlParameterSource(), (rs, i) -> new DataSearchSopTemplateResponse(
                rs.getLong("template_id"),
                rs.getString("template_code"),
                rs.getString("template_name"),
                rs.getInt("step_count")
        ));
    }

    /** 템플릿별 STEP(no·title) — 본문 steps[] 순서. no 가 숫자가 아니면 순번으로 대신한다. */
    public List<SopStepRow> findSopSteps(Collection<Long> templateIds) {
        String sql = """
                SELECT t.template_id,
                       CASE WHEN s.step->>'no' ~ '^[0-9]+$' THEN (s.step->>'no')::int ELSE s.ord::int END AS step_no,
                       s.step->>'title' AS title
                  FROM tbl_sop_template t
                 CROSS JOIN LATERAL jsonb_array_elements(
                        CASE WHEN jsonb_typeof(t.body->'steps') = 'array' THEN t.body->'steps' ELSE '[]'::jsonb END
                       ) WITH ORDINALITY AS s(step, ord)
                 WHERE t.template_id IN (:templateIds)
                 ORDER BY t.template_id, s.ord
                """;
        return jdbc.query(sql, new MapSqlParameterSource("templateIds", templateIds), (rs, i) -> new SopStepRow(
                rs.getLong("template_id"), rs.getInt("step_no"), rs.getString("title")));
    }

    public record SopStepRow(long templateId, int no, String title) {
    }

    /**
     * SOP 이벤트 1행(STEP 제외) — 서비스가 템플릿 STEP 을 붙인다.
     *
     * @param stepCompletedAt 클라이언트가 확인 때 보낸 sop_result.steps[] 의 STEP 번호(no) → completedAt (2026-12-07).
     *                        STEP 기록이 없는 이전 형식·미완료 이벤트는 빈 맵
     */
    public record SopEventRow(UUID eventId, OffsetDateTime occurredAt, Long templateId, String templateName,
                              Long deviceId, String deviceName, String deviceDisplayName,
                              String floorName, String zoneName, String ruleName,
                              boolean simulated, OffsetDateTime ackedAt,
                              Map<Integer, OffsetDateTime> stepCompletedAt) {
    }

    /** SOP 이벤트 조회 필터 — templateIds 가 비었거나 null 이면 전체. */
    public record SopEventFilter(Collection<Long> templateIds, Long floorId, String keyword, Boolean completed,
                                 OffsetDateTime from, OffsetDateTime toExclusive) {
    }

    /** 이벤트 → 템플릿 연결은 발생 시점 스냅샷 outputs.sop.templateId(문자/숫자 모두 허용). */
    private static final String SOP_FROM = """
              FROM tbl_event e
              LEFT JOIN tbl_device d            ON d.device_id   = e.device_id
              LEFT JOIN tbl_device_placement p  ON p.device_id   = d.device_id
              LEFT JOIN tbl_unity_loc_zone z    ON z.zone_id     = p.unity_zone_id
              LEFT JOIN tbl_unity_loc_floor f   ON f.floor_id    = z.floor_id
              LEFT JOIN tbl_sop_template t
                     ON t.template_id = CASE WHEN e.outputs->'sop'->>'templateId' ~ '^[0-9]+$'
                                             THEN (e.outputs->'sop'->>'templateId')::bigint END
             WHERE e.sop_enabled = true
               AND e.occurred_at >= :from
               AND e.occurred_at <  :toExclusive
            """;

    public List<SopEventRow> findSopEvents(SopEventFilter filter, int limit, long offset) {
        MapSqlParameterSource params = sopParams(filter)
                .addValue("limit", limit)
                .addValue("offset", offset);
        String sql = """
                SELECT e.event_id, e.occurred_at, t.template_id, t.template_name,
                       d.device_id, d.device_name, d.device_display_name,
                       f.floor_name, z.zone_name, e.rule_name, e.simulated, e.acked_at,
                       -- STEP 별 완료 시각 {"1":"2026-12-04T07:21:25Z", ...} — 기록 없으면 NULL
                       (SELECT jsonb_object_agg(x->>'no', x->>'completedAt')
                          FROM jsonb_array_elements(
                                 CASE WHEN jsonb_typeof(e.sop_result->'steps') = 'array'
                                      THEN e.sop_result->'steps' ELSE '[]'::jsonb END) AS x
                         WHERE x->>'no' ~ '^[0-9]+$'
                           AND x->>'completedAt' IS NOT NULL) AS step_completed
                """ + SOP_FROM + sopFilters(filter) + """
                 ORDER BY e.occurred_at DESC, e.event_id DESC
                 LIMIT :limit OFFSET :offset
                """;
        return jdbc.query(sql, params, (rs, i) -> new SopEventRow(
                rs.getObject("event_id", UUID.class),
                rs.getObject("occurred_at", OffsetDateTime.class),
                rs.getObject("template_id", Long.class),
                rs.getString("template_name"),
                rs.getObject("device_id", Long.class),
                rs.getString("device_name"),
                rs.getString("device_display_name"),
                rs.getString("floor_name"),
                rs.getString("zone_name"),
                rs.getString("rule_name"),
                rs.getBoolean("simulated"),
                rs.getObject("acked_at", OffsetDateTime.class),
                parseStepCompleted(rs.getString("step_completed"))
        ));
    }

    /** {"1":"2026-12-04T07:21:25Z", ...} → {1: OffsetDateTime}. 형식이 틀린 항목은 건너뛴다(조회 자체는 막지 않음). */
    private Map<Integer, OffsetDateTime> parseStepCompleted(String json) {
        if (json == null) {
            return Map.of();
        }
        Map<Integer, OffsetDateTime> out = new HashMap<>();
        try {
            JsonNode node = objectMapper.readTree(json);
            node.fields().forEachRemaining(e -> {
                try {
                    out.put(Integer.parseInt(e.getKey()), OffsetDateTime.parse(e.getValue().asText()));
                } catch (NumberFormatException | DateTimeParseException ex) {
                    log.debug("sop_result STEP completedAt 형식 오류 — 건너뜀: no={}, value={}", e.getKey(), e.getValue());
                }
            });
        } catch (JsonProcessingException ex) {
            log.warn("sop_result STEP 완료 시각 파싱 실패 — 무시: {}", ex.getMessage());
            return Map.of();
        }
        return out;
    }

    public long countSopEvents(SopEventFilter filter) {
        String sql = "SELECT count(*) " + SOP_FROM + sopFilters(filter);
        Long n = jdbc.queryForObject(sql, sopParams(filter), Long.class);
        return n != null ? n : 0L;
    }

    private static String sopFilters(SopEventFilter f) {
        StringBuilder sb = new StringBuilder();
        if (f.templateIds() != null && !f.templateIds().isEmpty()) {
            sb.append("   AND t.template_id IN (:templateIds)\n");
        }
        if (f.floorId() != null) {
            sb.append("   AND f.floor_id = :floorId\n");
        }
        if (f.keyword() != null) {
            sb.append("   AND (d.device_name ILIKE :keyword ESCAPE '\\' OR d.device_display_name ILIKE :keyword ESCAPE '\\'")
              .append(" OR f.floor_name ILIKE :keyword ESCAPE '\\' OR z.zone_name ILIKE :keyword ESCAPE '\\')\n");
        }
        if (f.completed() != null) {
            sb.append(f.completed() ? "   AND e.acked_at IS NOT NULL\n" : "   AND e.acked_at IS NULL\n");
        }
        return sb.toString();
    }

    private static MapSqlParameterSource sopParams(SopEventFilter f) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", f.from())
                .addValue("toExclusive", f.toExclusive());
        if (f.templateIds() != null && !f.templateIds().isEmpty()) params.addValue("templateIds", f.templateIds());
        if (f.floorId() != null) params.addValue("floorId", f.floorId());
        if (f.keyword() != null) params.addValue("keyword", "%" + escapeLike(f.keyword()) + "%");
        return params;
    }

    /** 기간은 반열린 구간 [from, toExclusive) — 종료일 하루 전체를 빠짐없이 포함하려고 "다음 날 00:00 미만" 으로 건다. */
    private static MapSqlParameterSource historyParams(Collection<Long> deviceIds, OffsetDateTime from,
                                                       OffsetDateTime toExclusive) {
        return new MapSqlParameterSource("deviceIds", deviceIds)
                .addValue("from", from)
                .addValue("toExclusive", toExclusive);
    }
}
