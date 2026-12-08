package com.mpole.hana.hqsbuilding.sync.job;

import com.mpole.hana.hqsbuilding.partner.PartnerApiClient;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.RawPage;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.SeatUsageItem;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import com.mpole.hana.hqsbuilding.sync.SyncJobRunner;
import com.mpole.hana.hqsbuilding.sync.SyncProperties;
import com.mpole.hana.hqsbuilding.sync.SyncResult;
import com.mpole.hana.hqsbuilding.sync.dto.SyncRunResponse;
import com.mpole.hana.hqsbuilding.sync.repository.UsageRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 이용 스냅샷 (기본 5분).
 *
 * <pre>
 * USAGE_SEAT       : seats/usage → 중복 정리 → [TX] 현재 상태 교체 · 스냅샷 · 층별 스냅샷 · 세션 · 현재 시간 버킷 집계
 * USAGE_ROOM_RAW   : rooms/usage   → 원문 보관 (구조 미정, Gap R1)
 * USAGE_LOCKER_RAW : lockers/usage → 원문 보관 (구조 미정, Gap L1)
 * </pre>
 * 슬롯 시각을 키로 쓰므로 같은 슬롯 재실행은 멱등. Partner 장애로 놓친 슬롯은 채우지 않는다(과거 조회 불가).
 */
@Component
public class UsageSnapshotJob {

    public static final String SPACE_SEAT = "SEAT";

    private final PartnerApiClient partner;
    private final UsageRepository repo;
    private final SyncJobRunner runner;
    private final SyncProperties props;
    private final SyncClock clock;
    private final TransactionTemplate tx;

    public UsageSnapshotJob(PartnerApiClient partner, UsageRepository repo, SyncJobRunner runner,
                            SyncProperties props, SyncClock clock, TransactionTemplate tx) {
        this.partner = partner;
        this.repo = repo;
        this.runner = runner;
        this.props = props;
        this.clock = clock;
        this.tx = tx;
    }

    @Scheduled(cron = "${app.sync.usage-cron}", zone = "${app.zone}")
    public void scheduled() {
        runAll(true);
    }

    public List<SyncRunResponse> runAll(boolean scheduled) {
        List<SyncRunResponse> out = new ArrayList<>();
        SyncRunResponse seat = runner.run("USAGE_SEAT", scheduled, this::syncSeat);
        if (seat == null) {
            return out;   // 비활성
        }
        out.add(seat);
        out.add(runner.run("USAGE_ROOM_RAW", scheduled, () -> keepRaw(PartnerApiClient.PATH_ROOM_USAGE)));
        out.add(runner.run("USAGE_LOCKER_RAW", scheduled, () -> keepRaw(PartnerApiClient.PATH_LOCKER_USAGE)));
        return out;
    }

    SyncResult syncSeat() {
        OffsetDateTime slot = clock.slot(props.usageIntervalMinutes());
        List<SeatUsageItem> items = partner.seatUsage();
        SeatUsageDedup.Result d = SeatUsageDedup.apply(items);
        OffsetDateTime now = clock.now();
        Integer saved = tx.execute(status -> {
            int n = repo.replaceSeatCurrent(d.perSeat(), now);
            repo.insertSeatSnapshot(d.perSeat(), slot);
            repo.upsertSeatFloorSnapshot(slot);
            repo.upsertSeatSessions(d.perUsage(), slot, slot.toLocalDate());
            repo.upsertHourly(SPACE_SEAT, SyncClock.hourOf(slot));
            return n;
        });
        int dupes = items.size() - d.perSeat().size() - d.dropped();
        String msg = "slot=" + slot.toLocalTime()
                + (dupes > 0 ? " 중복정리 " + dupes + "건" : "")
                + (d.dropped() > 0 ? " 식별자없음 " + d.dropped() + "건 제외" : "");
        return new SyncResult(items.size(), saved == null ? 0 : saved, 0, msg);
    }

    SyncResult keepRaw(String path) {
        RawPage page = partner.raw(path);
        repo.insertRawPayload(path, clock.now(), page.totalCount(), page.body());
        return new SyncResult(page.totalCount(), 1, 0, page.totalCount() > 0 ? "데이터 있음 — 구조 확인 필요" : null);
    }
}
