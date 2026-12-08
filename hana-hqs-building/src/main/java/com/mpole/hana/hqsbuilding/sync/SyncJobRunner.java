package com.mpole.hana.hqsbuilding.sync;

import com.mpole.hana.hqsbuilding.partner.PartnerException;
import com.mpole.hana.hqsbuilding.sync.dto.SyncRunResponse;
import com.mpole.hana.hqsbuilding.sync.repository.SyncLogRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 모든 동기화 잡의 공통 실행 틀.
 *
 * <pre>
 * scheduled 이고 app.sync.enabled=false → 아무것도 안 함 (개발 PC 중복 쓰기 방지)
 * 같은 잡이 실행 중 → SKIP 기록 후 반환 (잡별 ReentrantLock.tryLock)
 * sync_log RUNNING → body 실행 → SUCCESS / FAIL 기록
 * 예외는 삼킨다 — 한 잡의 실패가 다른 잡·스케줄러에 번지지 않게
 * </pre>
 */
@Slf4j
@Component
public class SyncJobRunner {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAIL = "FAIL";
    public static final String SKIP = "SKIP";
    private static final String RUNNING = "RUNNING";

    private final SyncProperties props;
    private final SyncLogRepository logs;
    private final SyncClock clock;
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public SyncJobRunner(SyncProperties props, SyncLogRepository logs, SyncClock clock) {
        this.props = props;
        this.logs = logs;
        this.clock = clock;
    }

    /**
     * @param jobName   sync_log.job_name
     * @param scheduled 스케줄 실행이면 true (enabled 검사), 수동 트리거면 false
     * @return 실행 결과. 스케줄인데 비활성이면 null
     */
    public SyncRunResponse run(String jobName, boolean scheduled, Supplier<SyncResult> body) {
        if (scheduled && !props.enabled()) {
            return null;
        }
        ReentrantLock lock = locks.computeIfAbsent(jobName, k -> new ReentrantLock());
        if (!lock.tryLock()) {
            log.warn("[SYNC:{}] 이전 실행이 아직 진행 중 — 건너뜀", jobName);
            long id = logs.start(jobName, clock.now(), SKIP);
            logs.finish(id, clock.now(), SKIP, null, null, null, null, "이전 실행 진행 중");
            return new SyncRunResponse(jobName, SKIP, null, null, null, "이전 실행 진행 중");
        }
        long id;
        try {
            id = logs.start(jobName, clock.now(), RUNNING);
        } catch (RuntimeException e) {
            lock.unlock();
            log.error("[SYNC:{}] sync_log 기록 실패 — 잡 중단: {}", jobName, e.getMessage());
            return new SyncRunResponse(jobName, FAIL, null, null, null, "sync_log 기록 실패: " + e.getMessage());
        }
        long started = System.nanoTime();
        try {
            SyncResult r = body.get();
            logs.finish(id, clock.now(), SUCCESS, r.fetched(), r.upserted(), r.deleted(), null, r.message());
            log.info("[SYNC:{}] 성공 fetched={} upserted={} deleted={} {}ms{}", jobName, r.fetched(), r.upserted(),
                    r.deleted(), (System.nanoTime() - started) / 1_000_000, r.message() == null ? "" : " — " + r.message());
            return new SyncRunResponse(jobName, SUCCESS, r.fetched(), r.upserted(), r.deleted(), r.message());
        } catch (RuntimeException e) {
            Integer http = e instanceof PartnerException pe ? pe.getHttpStatus() : null;
            String msg = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.error("[SYNC:{}] 실패 {}", jobName, msg, e instanceof PartnerException ? null : e);
            safeFinishFail(id, http, msg);
            return new SyncRunResponse(jobName, FAIL, null, null, null, msg);
        } finally {
            lock.unlock();
        }
    }

    private void safeFinishFail(long id, Integer http, String msg) {
        try {
            logs.finish(id, clock.now(), FAIL, null, null, null, http, msg);
        } catch (RuntimeException e) {
            log.error("sync_log FAIL 기록 실패 id={}: {}", id, e.getMessage());
        }
    }
}
