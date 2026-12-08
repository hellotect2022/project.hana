package com.mpole.hana.digitaltwin.external.hqs.wc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mpole.hana.digitaltwin.external.hqs.wc.dto.HqsWcButtonActionRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 화장실 물리버튼 조치 결과 저장 (2026-10-30).
 *
 * <pre>
 *   버튼 눌림 → 우리 → HQS wcButton (WcButtonService)
 *   HQS 조치 결과 → 여기 → tbl_hqs_wc_button_action (장비당 1행 덮어쓰기) → core2.vw_hanadream_01 → 통합 SI
 * </pre>
 *
 * <p>JPA 를 쓰지 않는다 — 우리가 읽을 일이 없고(SI 가 뷰로 읽는다) 하는 일이 upsert 한 문장뿐이다.</p>
 *
 * <p>이력은 남기지 않는다(HQS·SI 합의). 받은 순서대로 덮어쓴다 — 조치대기는 조치 시각이 없어서
 * "더 최근 값만 반영" 같은 순서 검사를 걸 수 없다.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HqsWcButtonActionService {

    private static final String FIND_DEVICE_SQL = """
            SELECT device_id 
            FROM tbl_device 
            WHERE device_name like :deviceName
            AND device_key LIKE 'ELEC_BTN_TB_%'
            """;

    private static final String UPSERT_SQL = """
            INSERT INTO tbl_hqs_wc_button_action
                   (device_id, device_name, action_status, action_at, action_company, action_dept, action_user,
                    last_payload, updated_at)
            VALUES (:deviceId, :deviceName, :actionStatus, :actionAt, :actionCompany, :actionDept, :actionUser,
                    CAST(:payload AS jsonb), now())
            ON CONFLICT (device_id) DO UPDATE
               SET device_name    = EXCLUDED.device_name,
                   action_status  = EXCLUDED.action_status,
                   action_at      = EXCLUDED.action_at,
                   action_company = EXCLUDED.action_company,
                   action_dept    = EXCLUDED.action_dept,
                   action_user    = EXCLUDED.action_user,
                   last_payload   = EXCLUDED.last_payload,
                   updated_at     = EXCLUDED.updated_at
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 조치 결과 1건을 저장한다.
     *
     * @throws IllegalArgumentException 없는 장비명 (→ IF110). 조치일시 형식 오류는 컨트롤러 앞에서 IF110
     * @throws IllegalStateException    같은 이름의 장비가 여럿 — 우리 데이터 문제 (→ IF310)
     */
    public void save(HqsWcButtonActionRequest request) {
        String deviceName = request.deviceName().trim();
        Long deviceId = resolveDevice(deviceName);
        OffsetDateTime actionAt = request.actionAt();

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("deviceId", deviceId)
                .addValue("deviceName", deviceName)
                .addValue("actionStatus", request.actionStatus().trim())
                .addValue("actionAt", actionAt)
                .addValue("actionCompany", trimToNull(request.actionCompany()))
                .addValue("actionDept", trimToNull(request.actionDept()))
                .addValue("actionUser", trimToNull(request.actionUser()))
                .addValue("payload", toJson(request));
        jdbcTemplate.update(UPSERT_SQL, params);

        log.info("[HQS wcButtonAction] {}(device_id={}) {} {} {}/{}/{}", deviceName, deviceId,
                request.actionStatus(), actionAt, request.actionCompany(), request.actionDept(), request.actionUser());
    }

    /** device_name → device_id. 0건이면 요청 오류, 2건 이상이면 어느 장비인지 알 수 없어 거부 */
    private Long resolveDevice(String deviceName) {
        List<Long> ids = jdbcTemplate.queryForList(FIND_DEVICE_SQL, Map.of("deviceName", deviceName), Long.class);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("장비 없음 deviceName=" + deviceName);
        }
        if (ids.size() > 1) {
            throw new IllegalStateException("같은 이름의 장비가 " + ids.size() + "대 deviceName=" + deviceName);
        }
        return ids.get(0);
    }

    private static String trimToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    private String toJson(HqsWcButtonActionRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
