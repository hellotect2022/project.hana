package com.mpole.hana.hqsbuilding.sync.job;

import com.mpole.hana.hqsbuilding.sync.SyncClock;
import com.mpole.hana.hqsbuilding.sync.SyncJobRunner;
import com.mpole.hana.hqsbuilding.sync.SyncProperties;
import com.mpole.hana.hqsbuilding.sync.SyncResult;
import com.mpole.hana.hqsbuilding.sync.dto.SyncRunResponse;
import com.mpole.hana.hqsbuilding.sync.repository.HousekeepingRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 일별 집계 확정(00:10, 전일) · 보존 정리(04:00). Partner 호출 없음.
 */
@Component
public class HousekeepingJob {

    private final HousekeepingRepository repo;
    private final SyncJobRunner runner;
    private final SyncProperties props;
    private final SyncClock clock;

    public HousekeepingJob(HousekeepingRepository repo, SyncJobRunner runner, SyncProperties props, SyncClock clock) {
        this.repo = repo;
        this.runner = runner;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.sync.daily-aggregate-cron}", zone = "${app.zone}")
    public void scheduledDaily() {
        aggregate(clock.today().minusDays(1), true);
    }

    @Scheduled(cron = "${app.sync.retention-cron}", zone = "${app.zone}")
    public void scheduledRetention() {
        retention(true);
    }

    /** 특정 일 집계 (재계산 가능 — upsert) */
    public SyncRunResponse aggregate(LocalDate date, boolean scheduled) {
        return runner.run("AGGREGATE_DAILY", scheduled, () -> {
            OffsetDateTime bizStart = clock.at(date, props.businessStartHour());
            OffsetDateTime bizEnd = clock.at(date, props.businessEndHour());
            int n = repo.upsertDailySeat(date, bizStart, bizEnd, props.usageIntervalMinutes());
            return new SyncResult(0, n, 0, "date=" + date);
        });
    }

    public SyncRunResponse retention(boolean scheduled) {
        return runner.run("RETENTION", scheduled, () -> {
            SyncProperties.Retention r = props.retention();
            OffsetDateTime now = clock.now();
            int deleted = repo.deleteSeatSnapshotBefore(now.minusDays(r.seatSnapshotDays()))
                    + repo.deleteFloorSnapshotBefore(now.minusDays(r.floorSnapshotDays()))
                    + repo.deleteCongestionBefore(now.minusDays(r.congestionDays()))
                    + repo.deleteSyncLogBefore(now.minusDays(r.syncLogDays()))
                    + repo.deleteRawPayloadBefore(now.minusDays(r.rawPayloadDays()));
            return new SyncResult(0, 0, deleted, null);
        });
    }
}
