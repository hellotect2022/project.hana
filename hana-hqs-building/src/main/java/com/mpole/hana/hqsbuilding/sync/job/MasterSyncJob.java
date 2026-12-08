package com.mpole.hana.hqsbuilding.sync.job;

import com.mpole.hana.hqsbuilding.partner.PartnerApiClient;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.*;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import com.mpole.hana.hqsbuilding.sync.SyncJobRunner;
import com.mpole.hana.hqsbuilding.sync.SyncProperties;
import com.mpole.hana.hqsbuilding.sync.SyncResult;
import com.mpole.hana.hqsbuilding.sync.dto.SyncRunResponse;
import com.mpole.hana.hqsbuilding.sync.repository.MasterRepository;
import com.mpole.hana.hqsbuilding.sync.repository.MasterRepository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 마스터 동기화 — 매일 새벽 + 기동 직후 + 수동 트리거.
 * 엔드포인트마다 별도 잡(sync_log 1행)·별도 트랜잭션. 하나가 실패해도 나머지는 진행.
 */
@Slf4j
@Component
public class MasterSyncJob {

    private final PartnerApiClient partner;
    private final MasterRepository repo;
    private final SyncJobRunner runner;
    private final SyncProperties props;
    private final SyncClock clock;
    private final TransactionTemplate tx;

    public MasterSyncJob(PartnerApiClient partner, MasterRepository repo, SyncJobRunner runner,
                         SyncProperties props, SyncClock clock, TransactionTemplate tx) {
        this.partner = partner;
        this.repo = repo;
        this.runner = runner;
        this.props = props;
        this.clock = clock;
        this.tx = tx;
    }

    @Scheduled(cron = "${app.sync.master-cron}", zone = "${app.zone}")
    public void scheduled() {
        runAll(true);
    }

    /** 기동 직후 1회 — 기동을 막지 않도록 별도 Virtual Thread */
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (props.enabled() && props.masterOnStartup()) {
            Thread.ofVirtual().name("master-sync-startup").start(() -> runAll(true));
        }
    }

    public List<SyncRunResponse> runAll(boolean scheduled) {
        List<SyncRunResponse> out = new ArrayList<>();
        add(out, runner.run("MASTER_FLOOR", scheduled, this::syncFloors));
        add(out, runner.run("MASTER_SEAT", scheduled, this::syncSeats));
        add(out, runner.run("MASTER_ROOM", scheduled, this::syncRooms));
        add(out, runner.run("MASTER_LOCKER", scheduled, this::syncLockers));
        add(out, runner.run("MASTER_FACILITY", scheduled, this::syncFacilities));
        add(out, runner.run("MASTER_PROGRAM", scheduled, this::syncPrograms));
        return out;
    }

    private static void add(List<SyncRunResponse> out, SyncRunResponse r) {
        if (r != null) {
            out.add(r);
        }
    }

    SyncResult syncFloors() {
        List<FloorItem> items = partner.floors();
        return replace(MasterRepository.Table.FLOOR, items.size(), at -> repo.upsertFloors(items, at));
    }

    SyncResult syncSeats() {
        List<SeatItem> items = partner.seats();
        return replace(MasterRepository.Table.SEAT, items.size(), at -> repo.upsertSeats(items, at));
    }

    SyncResult syncRooms() {
        List<RoomItem> items = partner.rooms();
        return replace(MasterRepository.Table.ROOM, items.size(), at -> repo.upsertRooms(items, at));
    }

    SyncResult syncLockers() {
        List<LockerItem> items = partner.lockers();
        Map<Long, LockerGroup> groups = new LinkedHashMap<>();
        for (LockerItem i : items) {
            if (i.lockerGroupId() != null) {
                groups.putIfAbsent(i.lockerGroupId(), new LockerGroup(i.lockerGroupId(), i.lockerGroupName(), i.floorId()));
            }
        }
        List<LockerGroup> groupList = List.copyOf(groups.values());
        return inTx(() -> {
            OffsetDateTime at = clock.now();
            int activeGroups = repo.countActive(MasterRepository.Table.LOCKER_GROUP);
            int activeLockers = repo.countActive(MasterRepository.Table.LOCKER);
            int up = repo.upsertLockerGroups(groupList, at) + repo.upsertLockers(items, at);
            Deleted g = softDelete(MasterRepository.Table.LOCKER_GROUP, groupList.size(), activeGroups, at);
            Deleted l = softDelete(MasterRepository.Table.LOCKER, items.size(), activeLockers, at);
            return new SyncResult(items.size(), up, g.count + l.count, join(g.warning, l.warning));
        });
    }

    SyncResult syncFacilities() {
        List<WelfareItem> items = partner.welfare();
        List<Long> ids = items.stream().map(WelfareItem::facilityId).filter(Objects::nonNull).toList();
        List<OperatingHourRow> hours = new ArrayList<>();
        for (WelfareItem w : items) {
            if (w.facilityId() == null || w.operatingHourList() == null) {
                continue;
            }
            for (OperatingHour h : w.operatingHourList()) {
                if (h.weekday() != null && h.weekday() >= 1 && h.weekday() <= 7) {
                    hours.add(new OperatingHourRow(w.facilityId(), h));
                }
            }
        }
        return inTx(() -> {
            OffsetDateTime at = clock.now();
            int active = repo.countActive(MasterRepository.Table.FACILITY);
            int up = repo.upsertFacilities(items, at);
            repo.replaceOperatingHours(ids, hours);
            Deleted d = softDelete(MasterRepository.Table.FACILITY, items.size(), active, at);
            return new SyncResult(items.size(), up, d.count, d.warning);
        });
    }

    /** 프로그램은 삭제 단계 없음 — 과거 예약이 참조 */
    SyncResult syncPrograms() {
        List<ProgramGroupItem> groups = partner.programs();
        List<Program> rows = new ArrayList<>();
        for (ProgramGroupItem g : groups) {
            if (g.programList() == null) {
                continue;
            }
            for (ProgramItem p : g.programList()) {
                if (p.programId() != null) {
                    rows.add(new Program(g.facilityId(), p));
                }
            }
        }
        return inTx(() -> SyncResult.of(rows.size(), repo.upsertPrograms(rows, clock.now())));
    }

    // ── 공통 ──

    private interface Upsert {
        int apply(OffsetDateTime syncedAt);
    }

    private record Deleted(int count, String warning) {
    }

    /** 활성 수 확인 → upsert → (가드 통과 시) 소프트 삭제 — 한 트랜잭션 */
    private SyncResult replace(MasterRepository.Table table, int fetched, Upsert upsert) {
        return inTx(() -> {
            OffsetDateTime at = clock.now();
            int active = repo.countActive(table);
            int up = upsert.apply(at);
            Deleted d = softDelete(table, fetched, active, at);
            return new SyncResult(fetched, up, d.count, d.warning);
        });
    }

    /**
     * 수신 건수가 기존 활성 건수 × guard 비율 미만이면 삭제하지 않는다 —
     * 빈 응답·부분 장애로 마스터가 통째로 지워지는 것을 막는다.
     */
    private Deleted softDelete(MasterRepository.Table table, int fetched, int activeBefore, OffsetDateTime syncedAt) {
        if (activeBefore > 0 && fetched < activeBefore * props.masterDeleteGuardRatio()) {
            String w = table + " 수신 " + fetched + "건 < 기존 " + activeBefore + "건×" + props.masterDeleteGuardRatio()
                    + " → 소프트 삭제 생략";
            log.warn("[SYNC] {}", w);
            return new Deleted(0, w);
        }
        return new Deleted(repo.softDelete(table, syncedAt, clock.now()), null);
    }

    private SyncResult inTx(Supplier<SyncResult> body) {
        return tx.execute(status -> body.get());
    }

    private static String join(String a, String b) {
        if (a == null) return b;
        if (b == null) return a;
        return a + " / " + b;
    }
}
