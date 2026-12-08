package com.mpole.hana.hqsbuilding.sync.repository;

import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.CongestionItem;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.ReservationItem;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

import static com.mpole.hana.hqsbuilding.sync.repository.Batch.ts;

/** 누적형 데이터 쓰기 — 복지시설 예약 · CCTV 혼잡도. */
@Repository
public class EventRepository {

    /** 예약 + 소속(프로그램·시설·층) */
    public record Reservation(Long facilityId, Integer floorId, Long programId, ReservationItem item) {
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final String upsertReservation;
    private final String upsertCongestionPost;
    private final String insertCongestionMeasure;

    public EventRepository(NamedParameterJdbcTemplate jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.upsertReservation = sql.get("sync/reservation/upsert");
        this.upsertCongestionPost = sql.get("sync/congestion/upsert-post");
        this.insertCongestionMeasure = sql.get("sync/congestion/insert-measure");
    }

    public int upsertReservations(List<Reservation> rows, OffsetDateTime seenAt) {
        return Batch.run(jdbc, upsertReservation, rows, r -> {
            ReservationItem i = r.item();
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("reservationId", i.reservationId())
                    .addValue("programId", r.programId())
                    .addValue("facilityId", r.facilityId())
                    .addValue("floorId", r.floorId())
                    .addValue("departmentId", i.departmentId())
                    .addValue("departmentName", i.departmentName())
                    .addValue("reservationStatusCode", i.reservationStatusCode());
            ts(p, "reservationStartDtm", i.reservationStartDtm());
            ts(p, "reservationEndDtm", i.reservationEndDtm());
            ts(p, "reservedDtm", i.reservedDtm());
            ts(p, "canceledDtm", i.canceledDtm());
            ts(p, "srcUpdateDtm", i.updateDtm());
            return ts(p, "seenAt", seenAt);
        });
    }

    public int upsertCongestionPosts(List<CongestionItem> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertCongestionPost, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("postId", r.congestionPostInfoId())
                    .addValue("postName", r.congestionPostName())
                    .addValue("floorId", r.floorId())
                    .addValue("parkYn", Boolean.TRUE.equals(r.parkYn()));
            return ts(p, "syncedAt", syncedAt);
        });
    }

    /** @return 새로 저장된 측정 건수 (같은 측정시각은 무시) */
    public int insertCongestionMeasures(List<CongestionItem> rows) {
        return Batch.run(jdbc, insertCongestionMeasure, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("postId", r.congestionPostInfoId())
                    .addValue("objectCount", r.objectCountSum())
                    .addValue("shareRate", r.shareRateSum())
                    .addValue("statusName", r.congestionStatusName());
            return ts(p, "measuredAt", r.measurementDateTime());
        });
    }
}
