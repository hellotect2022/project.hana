package com.mpole.hana.hqsbuilding.sync.job;

import com.mpole.hana.hqsbuilding.partner.PartnerApiClient;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.CongestionItem;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import com.mpole.hana.hqsbuilding.sync.SyncJobRunner;
import com.mpole.hana.hqsbuilding.sync.SyncResult;
import com.mpole.hana.hqsbuilding.sync.dto.SyncRunResponse;
import com.mpole.hana.hqsbuilding.sync.repository.EventRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * CCTV 혼잡도 (기본 1분). 측정 지점 upsert + 측정값 insert (같은 측정시각은 무시).
 * upserted = 새로 저장된 측정 건수 → 0 이면 측정이 갱신되지 않은 것.
 */
@Component
public class CongestionSyncJob {

    private final PartnerApiClient partner;
    private final EventRepository repo;
    private final SyncJobRunner runner;
    private final SyncClock clock;
    private final TransactionTemplate tx;

    public CongestionSyncJob(PartnerApiClient partner, EventRepository repo, SyncJobRunner runner,
                             SyncClock clock, TransactionTemplate tx) {
        this.partner = partner;
        this.repo = repo;
        this.runner = runner;
        this.clock = clock;
        this.tx = tx;
    }

    @Scheduled(cron = "${app.sync.congestion-cron}", zone = "${app.zone}")
    public void scheduled() {
        run(true);
    }

    public SyncRunResponse run(boolean scheduled) {
        return runner.run("CONGESTION", scheduled, this::sync);
    }

    SyncResult sync() {
        List<CongestionItem> items = partner.congestion().stream()
                .filter(i -> i.congestionPostInfoId() != null && i.measurementDateTime() != null)
                .toList();
        Integer inserted = tx.execute(s -> {
            repo.upsertCongestionPosts(items, clock.now());
            return repo.insertCongestionMeasures(items);
        });
        return SyncResult.of(items.size(), inserted == null ? 0 : inserted);
    }
}
