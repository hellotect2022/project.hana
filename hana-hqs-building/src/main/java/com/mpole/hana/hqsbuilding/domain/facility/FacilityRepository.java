package com.mpole.hana.hqsbuilding.domain.facility;

import com.mpole.hana.hqsbuilding.domain.common.DateRange;
import com.mpole.hana.hqsbuilding.domain.facility.FacilityDto.*;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class FacilityRepository {

    private final JdbcClient jdbc;
    private final String selectFacilities;
    private final String selectFacility;
    private final String selectOperatingHours;
    private final String selectTodayReservations;
    private final String selectActivePrograms;
    private final String selectByFacility;
    private final String selectHourly;
    private final String selectDataFrom;

    public FacilityRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.selectFacilities = sql.get("facility/select-facilities");
        this.selectFacility = sql.get("facility/select-facility");
        this.selectOperatingHours = sql.get("facility/select-operating-hours");
        this.selectTodayReservations = sql.get("facility/select-today-reservations");
        this.selectActivePrograms = sql.get("facility/select-active-programs");
        this.selectByFacility = sql.get("facility/select-reservation-by-facility");
        this.selectHourly = sql.get("facility/select-hourly");
        this.selectDataFrom = sql.get("facility/select-data-from");
    }

    public List<FacilityItem> findFacilities(List<Integer> floorIds, OffsetDateTime now, int isoDow) {
        return jdbc.sql(selectFacilities)
                .param("floorIds", floorIds)
                .param("now", now)
                .param("nowTime", now.toLocalTime())
                .param("isoDow", isoDow)
                .query(FacilityItem.class).list();
    }

    public Optional<FacilityItem> findFacility(long id, OffsetDateTime now, int isoDow) {
        return jdbc.sql(selectFacility)
                .param("facilityId", id)
                .param("now", now)
                .param("nowTime", now.toLocalTime())
                .param("isoDow", isoDow)
                .query(FacilityItem.class).optional();
    }

    public List<OperatingHour> findOperatingHours(long id) {
        return jdbc.sql(selectOperatingHours).param("facilityId", id).query(OperatingHour.class).list();
    }

    public TodayReservations todayReservations(long id, OffsetDateTime now, OffsetDateTime dayStart, OffsetDateTime dayEnd) {
        return jdbc.sql(selectTodayReservations)
                .param("facilityId", id)
                .param("now", now)
                .param("dayStart", dayStart)
                .param("dayEnd", dayEnd)
                .query(TodayReservations.class).single();
    }

    public List<ProgramItem> findActivePrograms(long id, OffsetDateTime now) {
        return jdbc.sql(selectActivePrograms).param("facilityId", id).param("now", now).query(ProgramItem.class).list();
    }

    public List<ByFacilityRow> byFacility(List<Integer> floorIds, DateRange r) {
        return jdbc.sql(selectByFacility)
                .param("floorIds", floorIds)
                .param("fromTs", r.fromTs())
                .param("toTs", r.toTs())
                .query(ByFacilityRow.class).list();
    }

    public List<HourlyRow> hourly(List<Integer> floorIds, DateRange r, String zone) {
        return jdbc.sql(selectHourly)
                .param("floorIds", floorIds)
                .param("fromTs", r.fromTs())
                .param("toTs", r.toTs())
                .param("zone", zone)
                .query(HourlyRow.class).list();
    }

    public OffsetDateTime dataFrom() {
        return jdbc.sql(selectDataFrom).query(OffsetDateTime.class).optional().orElse(null);
    }
}
