package com.mpole.hana.event.pipeline.value;

import com.mpole.hana.common.dto.DeviceBundle;
import com.mpole.hana.common.dto.XnPointData;
import com.mpole.hana.event.pipeline.energy.PointMetaCache;
import io.r2dbc.spi.Parameters;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 장비 실시간 값 <b>이력</b> (2026-10-28 재설계) — 장비 단위 JSONB 스냅샷을 {@code tbl_device_value_history} 에 쌓는다.
 *
 * <pre>
 *   PERIODIC  1분 정각마다(2026-11-02 5분→1분). 지난 저장 이후 새 값이 들어온 장비만(현재값 updated_at &gt; 장비별 마지막 저장 원본 시각)
 *   CHANGE    스키마 historyMode=CHANGE 인 태그 값이 이전과 달라지면 바로. 장비별로 change-buffer-ms 동안 모아 한 번
 *   EVENT     이벤트 발생(새 발생·재활성) 순간. event-delay-ms 뒤에 저장 — 그 사이 같은 묶음의 현재값 병합이 끝난다
 * </pre>
 *
 * <ul>
 *   <li>어느 이유든 저장 내용은 같다 — 그 순간의 {@code tbl_device_current_value.points} 통째(historyMode=NONE 태그만 뺀다).
 *       Kafka 묶음을 따로 모으지 않고 현재값에서 복사하므로 묶음에 일부 태그만 와도(MERGE) 이력에서 태그가 빠지지 않는다.</li>
 *   <li>장비별 마지막 저장 원본 시각은 {@code tbl_device_value_history_state} 에 둔다. Kafka 가 끊기면 updated_at 이 멈춰
 *       PERIODIC 은 0행 — 같은 값이 1분마다 쌓이지 않는다. CHANGE·EVENT 로 이미 최신을 저장했으면 다음 PERIODIC 도 건너뛴다.</li>
 *   <li>값 이력 저장·state 갱신은 SQL 한 문장(쓰기 CTE)이라 원자적이다. 88 에서 장비 10,122대 0.13초.</li>
 *   <li>CHANGE 판정용 직전 값은 메모리에만 있다. 기동 후 처음 본 값은 "바뀜"으로 보지 않는다(재기동 직후 전 장비가 한꺼번에
 *       저장되지 않게). 그래서 재기동 사이에 바뀐 값은 다음 PERIODIC 에 들어간다.</li>
 * </ul>
 *
 * <p>테이블·하이퍼테이블·압축은 scripts/current-value/2026-10-28-value-history-periodic.sql. 보존 삭제는 digitaltwin 의
 * 로그 보관 정책(DEVICE_VALUE_HISTORY)이 맡는다.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ValueHistoryService {

    public static final String TRIGGER_PERIODIC = "PERIODIC";
    public static final String TRIGGER_CHANGE = "CHANGE";
    public static final String TRIGGER_EVENT = "EVENT";

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final Duration BLOCK_TIMEOUT = Duration.ofSeconds(60);
    /** ConcurrentHashMap 은 null 값을 못 담는다 — valueRaw 가 null 인 것을 나타내는 표시 */
    private static final String NULL_VALUE = "\u0000null";

    /**
     * 현재값 → 값 이력 복사 + 장비별 마지막 저장 원본 시각 갱신. %s 자리에 대상 장비 조건이 들어간다.
     * 이력 PK(device_id, created_at) 가 겹치면 그 행만 건너뛴다(같은 분 재실행 등).
     */
    private static final String SNAPSHOT_SQL = """
            WITH none_tags AS (
                SELECT c.category_id, array_agg(btrim(s->>'tagName')) AS tags
                  FROM tbl_device_category c
                  CROSS JOIN LATERAL jsonb_array_elements(COALESCE(c.schema_definition, '[]'::jsonb)) s
                 WHERE upper(btrim(s->>'historyMode')) = 'NONE'
                 GROUP BY c.category_id
            ), cand AS (
                SELECT cv.device_id, cv.device_key, cv.updated_at,
                       CASE WHEN n.tags IS NULL THEN cv.points
                            ELSE COALESCE((SELECT jsonb_agg(x.e ORDER BY x.ord)
                                             FROM jsonb_array_elements(cv.points) WITH ORDINALITY x(e, ord)
                                            WHERE NOT (btrim(x.e->>'tagName') = ANY (n.tags))), '[]'::jsonb)
                       END AS points
                  FROM tbl_device_current_value cv
                  LEFT JOIN tbl_device d                      ON d.device_id = cv.device_id
                  LEFT JOIN none_tags n                       ON n.category_id = d.category_id
                  LEFT JOIN tbl_device_value_history_state st ON st.device_id = cv.device_id
                 WHERE cv.updated_at IS NOT NULL AND cv.points IS NOT NULL
                   AND %s
            ), ins AS (
                INSERT INTO tbl_device_value_history
                       (device_id, created_at, device_key, points, source_updated_at, trigger_type, event_id)
                SELECT device_id, :createdAt, device_key, points, updated_at, :trigger, :eventId 
                FROM cand
                ON CONFLICT (device_id, created_at) DO NOTHING
                RETURNING device_id, source_updated_at
            )
            INSERT INTO tbl_device_value_history_state AS s (device_id, last_source_at, last_saved_at)
            SELECT device_id, max(source_updated_at), now() 
            FROM ins 
            GROUP BY device_id
            ON CONFLICT (device_id) DO UPDATE
               SET last_source_at = GREATEST(s.last_source_at, EXCLUDED.last_source_at),
                   last_saved_at  = EXCLUDED.last_saved_at
            """;

    /** PERIODIC — 마지막 저장 이후 새 값이 들어온 장비 */
    private static final String PERIODIC_SQL = SNAPSHOT_SQL.formatted(
            "(st.last_source_at IS NULL OR cv.updated_at > st.last_source_at)");
    /** CHANGE·EVENT — 지정한 장비. 새 값 여부와 관계없이 저장(그 순간 상태가 목적) */
    private static final String DEVICES_SQL = SNAPSHOT_SQL.formatted("cv.device_id = ANY(:deviceIds)");

    private final DatabaseClient postgresDatabaseClient;
    private final PointMetaCache pointMetaCache;

    /** false 면 아무것도 저장하지 않는다. 테이블 마이그레이션(2026-10-28 SQL) 전에는 false 로 둘 것 */
    @Value("${hdt.value-history.enabled:false}")
    private boolean enabled;

    /** CHANGE — 이 시간 동안 바뀐 장비를 모아 한 번에 저장(값이 빠르게 오가는 태그의 폭증 방지) */
    @Value("${hdt.value-history.change-buffer-ms:1000}")
    private long changeBufferMs;

    /** EVENT — 발생 후 이만큼 기다렸다가 저장. 평가와 현재값 병합은 따로 돌아서, 바로 찍으면 방금 값이 아직 안 들어가 있을 수 있다 */
    @Value("${hdt.value-history.event-delay-ms:2000}")
    private long eventDelayMs;

    /** 기동 로그 표시용 — 실제 스케줄은 {@link #savePeriodic} 의 @Scheduled 가 같은 키를 읽는다 */
    @Value("${hdt.value-history.periodic-cron:0 * * * * *}")
    private String periodicCron;

    /** CHANGE 판정용 point_id → 직전 valueRaw */
    private final Map<Long, String> lastChangeValue = new ConcurrentHashMap<>();
    private final Sinks.Many<Long> changedDevices = Sinks.many().unicast().onBackpressureBuffer();

    @PostConstruct
    public void start() {
        log.info("[ValueHistory] 값 이력 enabled={} (PERIODIC cron '{}' / CHANGE 묶음 {}ms / EVENT 지연 {}ms)",
                enabled, periodicCron, changeBufferMs, eventDelayMs);
        if (!enabled) return;
        changedDevices.asFlux()
                .buffer(Duration.ofMillis(changeBufferMs))
                .filter(ids -> !ids.isEmpty())
                .publishOn(Schedulers.newSingle("value-history-change-thread"))
                .concatMap(ids -> saveDevices(new LinkedHashSet<>(ids), TRIGGER_CHANGE, OffsetDateTime.now(), null)
                        .onErrorResume(e -> {
                            log.error("[ValueHistory:CHANGE] 저장 실패(해당 묶음 skip): {}", e.getMessage());
                            return Mono.empty();
                        }))
                .subscribe(null, e -> log.error("[ValueHistory:CHANGE] 스트림 치명적 종료", e));
    }

    /** 1분 정각마다(KST). created_at 은 분 단위로 내린다(10:05:02 → 10:05:00) */
    @Scheduled(cron = "${hdt.value-history.periodic-cron:0 * * * * *}", zone = "Asia/Seoul", scheduler = "eventTaskScheduler")
    public void savePeriodic() {
        if (!enabled) return;
        OffsetDateTime bucketAt = OffsetDateTime.now(KST).truncatedTo(ChronoUnit.MINUTES);
        long start = System.currentTimeMillis();
        try {
            Long devices = postgresDatabaseClient.sql(PERIODIC_SQL)
                    .bind("createdAt", bucketAt)
                    .bind("trigger", TRIGGER_PERIODIC)
                    .bind("eventId", Parameters.in(UUID.class))
                    .fetch()
                    .rowsUpdated()
                    .block(BLOCK_TIMEOUT);
            log.info("[ValueHistory:PERIODIC] {} 장비 {}대 저장 {}ms", bucketAt, devices, System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.error("[ValueHistory:PERIODIC] {} 저장 실패(다음 주기에 계속): {}", bucketAt, e.getMessage());
        }
    }

    /**
     * 현재값 기록이 끝난 묶음을 받아 CHANGE 태그의 값 변화를 본다 — {@link CurrentValueService} 가 커밋 뒤에 부른다.
     * 바뀐 장비만 모아 두고, 실제 저장은 {@link #start} 의 구독이 change-buffer-ms 마다 한다(호출 쪽을 막지 않는다).
     */
    public void onCurrentValueWritten(List<DeviceBundle> bundles) {
        if (!enabled || bundles == null || bundles.isEmpty()) return;
        Set<Long> changePoints = pointMetaCache.historyChangePointIds();
        if (changePoints.isEmpty()) return;

        // 같은 배치에 같은 장비가 여러 번 오면 시간순으로 봐야 중간 변화도 잡힌다
        List<DeviceBundle> ordered = bundles.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(DeviceBundle::timestamp, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        for (Long deviceId : detectChanges(ordered, changePoints, lastChangeValue)) {
            Sinks.EmitResult r = changedDevices.tryEmitNext(deviceId);
            if (r.isFailure()) {
                log.warn("[ValueHistory:CHANGE] 변화 장비 전달 실패 deviceId={} result={}", deviceId, r);
            }
        }
    }

    /**
     * CHANGE 태그 값이 직전과 달라진 장비. 처음 보는 포인트는 값만 기억하고 바뀜으로 치지 않는다.
     * {@code last} 를 갱신한다.
     */
    static Set<Long> detectChanges(Collection<DeviceBundle> bundles, Set<Long> changePoints, Map<Long, String> last) {
        Set<Long> changed = new LinkedHashSet<>();
        for (DeviceBundle b : bundles) {
            if (b == null || b.deviceId() == null || b.points() == null) continue;
            for (XnPointData p : b.points()) {
                if (p == null || p.pointId() == null || !changePoints.contains(p.pointId())) continue;
                String now = p.valueRaw() == null ? NULL_VALUE : p.valueRaw();
                String prev = last.put(p.pointId(), now);
                if (prev != null && !prev.equals(now)) {
                    changed.add(b.deviceId());
                }
            }
        }
        return changed;
    }

    /**
     * 이벤트 발생 순간의 장비 상태 저장(비동기, 호출 쪽을 막지 않는다). created_at = 발생 시각.
     * 같은 장비에서 같은 시각에 이벤트가 여러 개 나면 PK 가 겹쳐 첫 건만 남는다.
     */
    public void recordEvent(Long deviceId, UUID eventId, OffsetDateTime occurredAt) {
        if (!enabled || deviceId == null) return;
        OffsetDateTime at = occurredAt != null ? occurredAt : OffsetDateTime.now();
        Mono.delay(Duration.ofMillis(eventDelayMs))
                .then(saveDevices(List.of(deviceId), TRIGGER_EVENT, at, eventId))
                .subscribe(null, e -> log.error("[ValueHistory:EVENT] 저장 실패 deviceId={}, eventId={}: {}",
                        deviceId, eventId, e.getMessage()));
    }

    private Mono<Long> saveDevices(Collection<Long> deviceIds, String trigger, OffsetDateTime createdAt, UUID eventId) {
        long start = System.currentTimeMillis();
        return postgresDatabaseClient.sql(DEVICES_SQL)
                .bind("createdAt", createdAt)
                .bind("trigger", trigger)
                .bind("eventId", eventId != null ? Parameters.in(eventId) : Parameters.in(UUID.class))
                .bind("deviceIds", deviceIds.toArray(new Long[0]))
                .fetch()
                .rowsUpdated()
                .doOnNext(n -> log.info("[ValueHistory:{}] 장비 {}대 요청 / {}대 저장 {}ms{}", trigger, deviceIds.size(), n,
                        System.currentTimeMillis() - start, eventId != null ? " eventId=" + eventId : ""));
    }
}
