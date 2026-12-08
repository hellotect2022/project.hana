package com.mpole.hana.hqsbuilding.sync.job;

import com.mpole.hana.hqsbuilding.partner.PartnerApiClient;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.ReservationGroupItem;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.ReservationItem;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import com.mpole.hana.hqsbuilding.sync.SyncJobRunner;
import com.mpole.hana.hqsbuilding.sync.SyncResult;
import com.mpole.hana.hqsbuilding.sync.dto.SyncRunResponse;
import com.mpole.hana.hqsbuilding.sync.repository.EventRepository;
import com.mpole.hana.hqsbuilding.sync.repository.EventRepository.Reservation;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 복지시설 예약 누적 (기본 10분). 응답에서 빠진 예약은 지우지 않는다 (Gap W2).
 * 필수값(예약ID·시작·종료·상태)이 없는 예약은 건너뛴다.
 */
@Component
public class ReservationSyncJob {

    private final PartnerApiClient partner;
    private final EventRepository repo;
    private final SyncJobRunner runner;
    private final SyncClock clock;
    private final TransactionTemplate tx;

    public ReservationSyncJob(PartnerApiClient partner, EventRepository repo, SyncJobRunner runner,
                              SyncClock clock, TransactionTemplate tx) {
        this.partner = partner;
        this.repo = repo;
        this.runner = runner;
        this.clock = clock;
        this.tx = tx;
    }

    @Scheduled(cron = "${app.sync.reservation-cron}", zone = "${app.zone}")
    public void scheduled() {
        run(true);
    }

    public SyncRunResponse run(boolean scheduled) {
        return runner.run("RESERVATION", scheduled, this::sync);
    }

    SyncResult sync() {
        List<ReservationGroupItem> groups = partner.reservations();
        List<Reservation> rows = new ArrayList<>();
        int skipped = 0;
        for (ReservationGroupItem g : groups) {
            if (g.reservationList() == null) {
                continue;
            }
            for (ReservationItem r : g.reservationList()) {
                if (r.reservationId() == null || r.reservationStartDtm() == null || r.reservationEndDtm() == null
                        || r.reservationStatusCode() == null || g.programId() == null || g.facilityId() == null) {
                    skipped++;
                    continue;
                }
                rows.add(new Reservation(g.facilityId(), g.floorId() == null ? 0 : g.floorId(), g.programId(), r));
            }
        }
        Integer up = tx.execute(s -> repo.upsertReservations(rows, clock.now()));
        return new SyncResult(rows.size() + skipped, up == null ? 0 : up, 0,
                skipped > 0 ? "필수값 없음 " + skipped + "건 건너뜀" : null);
    }
}
