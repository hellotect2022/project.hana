package com.mpole.hana.hqsbuilding.sync.repository;

import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.*;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

import static com.mpole.hana.hqsbuilding.sync.repository.Batch.ts;

/** 마스터 테이블 upsert · 소프트 삭제. */
@Repository
public class MasterRepository {

    /** 소프트 삭제 대상 테이블 — SQL 의 {table} 은 이 값으로만 치환된다. */
    public enum Table {
        FLOOR("tbl_floor"), SEAT("tbl_seat"), ROOM("tbl_room"), LOCKER_GROUP("tbl_locker_group"),
        LOCKER("tbl_locker"), FACILITY("tbl_facility");

        final String name;

        Table(String name) {
            this.name = name;
        }
    }

    /** 사물함 응답에서 파생한 그룹 */
    public record LockerGroup(Long lockerGroupId, String lockerGroupName, Integer floorId) {
    }

    /** 프로그램 + 소속 시설 */
    public record Program(Long facilityId, ProgramItem item) {
    }

    /** 운영시간 + 소속 시설 */
    public record OperatingHourRow(Long facilityId, OperatingHour hour) {
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final String countActive;
    private final String softDelete;
    private final String upsertFloor;
    private final String upsertSeat;
    private final String upsertRoom;
    private final String upsertLockerGroup;
    private final String upsertLocker;
    private final String upsertFacility;
    private final String deleteOperatingHour;
    private final String insertOperatingHour;
    private final String upsertProgram;

    public MasterRepository(NamedParameterJdbcTemplate jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.countActive = sql.get("sync/master/count-active");
        this.softDelete = sql.get("sync/master/soft-delete");
        this.upsertFloor = sql.get("sync/master/upsert-floor");
        this.upsertSeat = sql.get("sync/master/upsert-seat");
        this.upsertRoom = sql.get("sync/master/upsert-room");
        this.upsertLockerGroup = sql.get("sync/master/upsert-locker-group");
        this.upsertLocker = sql.get("sync/master/upsert-locker");
        this.upsertFacility = sql.get("sync/master/upsert-facility");
        this.deleteOperatingHour = sql.get("sync/master/delete-operating-hour");
        this.insertOperatingHour = sql.get("sync/master/insert-operating-hour");
        this.upsertProgram = sql.get("sync/master/upsert-program");
    }

    public int countActive(Table table) {
        Integer n = jdbc.queryForObject(countActive.replace("{table}", table.name), new MapSqlParameterSource(), Integer.class);
        return n == null ? 0 : n;
    }

    public int softDelete(Table table, OffsetDateTime syncedAt, OffsetDateTime deletedAt) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        ts(p, "syncedAt", syncedAt);
        ts(p, "deletedAt", deletedAt);
        return jdbc.update(softDelete.replace("{table}", table.name), p);
    }

    public int upsertFloors(List<FloorItem> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertFloor, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("floorId", r.floorId())
                    .addValue("floorName", r.floorName())
                    .addValue("srtSeq", r.srtSeq())
                    .addValue("useYn", r.useYn() == null || r.useYn());
            ts(p, "srcUpdDtm", r.updDtm());
            return ts(p, "syncedAt", syncedAt);
        });
    }

    public int upsertSeats(List<SeatItem> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertSeat, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("seatId", r.seatId())
                    .addValue("seatName", r.seatName())
                    .addValue("seatTypeCode", r.seatTypeCode())
                    .addValue("floorId", r.floorId())
                    .addValue("isView", r.isView() == null || r.isView());
            ts(p, "srcUpdDtm", r.updDtm());
            return ts(p, "syncedAt", syncedAt);
        });
    }

    public int upsertRooms(List<RoomItem> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertRoom, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("roomId", r.roomId())
                    .addValue("roomName", r.roomName())
                    .addValue("roomTypeCode", r.roomTypeCode())
                    .addValue("roomCapacity", r.roomCapacity())
                    .addValue("floorId", r.floorId())
                    .addValue("isView", r.isView() == null || r.isView());
            ts(p, "srcUpdDtm", r.updDtm());
            return ts(p, "syncedAt", syncedAt);
        });
    }

    public int upsertLockerGroups(List<LockerGroup> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertLockerGroup, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("lockerGroupId", r.lockerGroupId())
                    .addValue("lockerGroupName", r.lockerGroupName())
                    .addValue("floorId", r.floorId());
            return ts(p, "syncedAt", syncedAt);
        });
    }

    public int upsertLockers(List<LockerItem> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertLocker, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("lockerRowId", r.lockerRowId())
                    .addValue("rowName", r.rowName())
                    .addValue("lockerGroupId", r.lockerGroupId())
                    .addValue("lockerTypeCode", r.lockerTypeCode())
                    .addValue("floorId", r.floorId())
                    .addValue("enabled", r.enabled() == null || r.enabled());
            ts(p, "srcUpdDtm", r.updDtm());
            return ts(p, "syncedAt", syncedAt);
        });
    }

    public int upsertFacilities(List<WelfareItem> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertFacility, rows, r -> {
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("facilityId", r.facilityId())
                    .addValue("facilityName", r.facilityName())
                    .addValue("floorId", r.floorId());
            ts(p, "srcUpdDtm", r.updateDtm());
            return ts(p, "syncedAt", syncedAt);
        });
    }

    /** 응답에 포함된 시설의 운영시간을 통째로 교체 */
    public int replaceOperatingHours(List<Long> facilityIds, List<OperatingHourRow> rows) {
        if (!facilityIds.isEmpty()) {
            jdbc.update(deleteOperatingHour, new MapSqlParameterSource("facilityIds", facilityIds));
        }
        return Batch.run(jdbc, insertOperatingHour, rows, r -> new MapSqlParameterSource()
                .addValue("facilityId", r.facilityId())
                .addValue("weekday", r.hour().weekday())
                .addValue("operateStatus", Boolean.TRUE.equals(r.hour().operateStatus()))
                .addValue("startTime", r.hour().startTime())
                .addValue("endTime", r.hour().endTime()));
    }

    public int upsertPrograms(List<Program> rows, OffsetDateTime syncedAt) {
        return Batch.run(jdbc, upsertProgram, rows, r -> {
            ProgramItem i = r.item();
            MapSqlParameterSource p = new MapSqlParameterSource()
                    .addValue("programId", i.programId())
                    .addValue("facilityId", r.facilityId())
                    .addValue("programName", i.programName())
                    .addValue("durationMaxPersons", i.durationMaxPersons());
            ts(p, "programStartDtm", i.programStartDtm());
            ts(p, "programEndDtm", i.programEndDtm());
            ts(p, "srcUpdDtm", i.updateDtm());
            return ts(p, "syncedAt", syncedAt);
        });
    }
}
