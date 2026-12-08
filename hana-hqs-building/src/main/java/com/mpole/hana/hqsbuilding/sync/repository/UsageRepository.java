package com.mpole.hana.hqsbuilding.sync.repository;

import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.SeatUsageItem;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static com.mpole.hana.hqsbuilding.sync.repository.Batch.ts;

/** 이용 스냅샷 쓰기 — 현재 상태 · 스냅샷 · 층별 스냅샷 · 세션 · 시간대 집계 · 원문. */
@Repository
public class UsageRepository {

    public static final String CHECKED_IN = "CHECKED_IN";

    private final NamedParameterJdbcTemplate jdbc;
    private final String deleteSeatCurrent;
    private final String insertSeatCurrent;
    private final String insertSeatSnapshot;
    private final String upsertSeatFloorSnapshot;
    private final String upsertSeatSession;
    private final String upsertHourly;
    private final String insertRawPayload;

    public UsageRepository(NamedParameterJdbcTemplate jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.deleteSeatCurrent = sql.get("sync/usage/delete-seat-current");
        this.insertSeatCurrent = sql.get("sync/usage/insert-seat-current");
        this.insertSeatSnapshot = sql.get("sync/usage/insert-seat-snapshot");
        this.upsertSeatFloorSnapshot = sql.get("sync/usage/upsert-seat-floor-snapshot");
        this.upsertSeatSession = sql.get("sync/usage/upsert-seat-session");
        this.upsertHourly = sql.get("sync/usage/upsert-hourly");
        this.insertRawPayload = sql.get("sync/usage/insert-raw-payload");
    }

    /** 현재 상태 전체 교체 (좌석당 1행으로 정리된 목록) */
    public int replaceSeatCurrent(List<SeatUsageItem> perSeat, OffsetDateTime observedAt) {
        jdbc.update(deleteSeatCurrent, new MapSqlParameterSource());
        return Batch.run(jdbc, insertSeatCurrent, perSeat, r -> ts(usageParams(r), "observedAt", observedAt));
    }

    public int insertSeatSnapshot(List<SeatUsageItem> perSeat, OffsetDateTime slot) {
        return Batch.run(jdbc, insertSeatSnapshot, perSeat, r -> ts(usageParams(r), "slot", slot));
    }

    public int upsertSeatFloorSnapshot(OffsetDateTime slot) {
        return jdbc.update(upsertSeatFloorSnapshot, ts(new MapSqlParameterSource(), "slot", slot));
    }

    /** usageId 단위 세션 누적 (usageId 로 정리된 목록) */
    public int upsertSeatSessions(List<SeatUsageItem> perUsage, OffsetDateTime slot, LocalDate usageDate) {
        return Batch.run(jdbc, upsertSeatSession, perUsage, r -> {
            boolean in = CHECKED_IN.equals(r.seatUsage());
            MapSqlParameterSource p = usageParams(r)
                    .addValue("usageDate", usageDate)
                    .addValue("checkedInIncrement", in ? 1 : 0);
            ts(p, "slot", slot);
            return ts(p, "checkedInAt", in ? slot : null);
        });
    }

    public int upsertHourly(String spaceType, OffsetDateTime bucketAt) {
        MapSqlParameterSource p = new MapSqlParameterSource("spaceType", spaceType);
        ts(p, "bucketAt", bucketAt);
        ts(p, "bucketEnd", bucketAt.plusHours(1));
        return jdbc.update(upsertHourly, p);
    }

    public void insertRawPayload(String endpoint, OffsetDateTime fetchedAt, int itemCount, String payload) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("endpoint", endpoint)
                .addValue("itemCount", itemCount)
                .addValue("payload", payload);
        jdbc.update(insertRawPayload, ts(p, "fetchedAt", fetchedAt));
    }

    private static MapSqlParameterSource usageParams(SeatUsageItem r) {
        return new MapSqlParameterSource()
                .addValue("seatId", r.seatId())
                .addValue("usageId", r.usageId())
                .addValue("seatUsage", r.seatUsage())
                .addValue("floorId", r.floorId())
                .addValue("departmentId", r.departmentId())
                .addValue("departmentName", r.departmentName());
    }
}
