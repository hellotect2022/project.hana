package com.mpole.hana.hqsbuilding.sync.repository;

import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static com.mpole.hana.hqsbuilding.sync.repository.Batch.ts;

/** 일별 집계 · 보존 정리. */
@Repository
public class HousekeepingRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final String upsertDailySeat;
    private final String deleteSeatSnapshot;
    private final String deleteFloorSnapshot;
    private final String deleteCongestion;
    private final String deleteSyncLog;
    private final String deleteRawPayload;

    public HousekeepingRepository(NamedParameterJdbcTemplate jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.upsertDailySeat = sql.get("sync/aggregate/upsert-daily-seat");
        this.deleteSeatSnapshot = sql.get("sync/retention/delete-seat-snapshot");
        this.deleteFloorSnapshot = sql.get("sync/retention/delete-floor-snapshot");
        this.deleteCongestion = sql.get("sync/retention/delete-congestion");
        this.deleteSyncLog = sql.get("sync/retention/delete-sync-log");
        this.deleteRawPayload = sql.get("sync/retention/delete-raw-payload");
    }

    /** 좌석 일별 집계. 사용률은 [bizStart, bizEnd) 시간 버킷만 사용 */
    public int upsertDailySeat(LocalDate date, OffsetDateTime bizStart, OffsetDateTime bizEnd, int intervalMinutes) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("usageDate", date)
                .addValue("intervalMinutes", intervalMinutes);
        ts(p, "bizStart", bizStart);
        ts(p, "bizEnd", bizEnd);
        return jdbc.update(upsertDailySeat, p);
    }

    public int deleteSeatSnapshotBefore(OffsetDateTime before) { return delete(deleteSeatSnapshot, before); }
    public int deleteFloorSnapshotBefore(OffsetDateTime before) { return delete(deleteFloorSnapshot, before); }
    public int deleteCongestionBefore(OffsetDateTime before) { return delete(deleteCongestion, before); }
    public int deleteSyncLogBefore(OffsetDateTime before) { return delete(deleteSyncLog, before); }
    public int deleteRawPayloadBefore(OffsetDateTime before) { return delete(deleteRawPayload, before); }

    private int delete(String sql, OffsetDateTime before) {
        return jdbc.update(sql, ts(new MapSqlParameterSource(), "before", before));
    }
}
