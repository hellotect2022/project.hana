package com.mpole.hana.hqsbuilding.domain.common;

import com.mpole.hana.hqsbuilding.domain.common.dto.HourlyUsage;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 시간 버킷(tbl_usage_hourly) 기반 기간 통계 — 공간 유형별로 재사용.
 * 현재는 SEAT 만 데이터가 있다 (ROOM·LOCKER 는 오토에버 이용정보 구조 확인 후).
 */
@Repository
public class StatsRepository {

    public record RateRow(BigDecimal inUseSum, BigDecimal totalSum) {
    }

    private final JdbcClient jdbc;
    private final String selectRate;
    private final String selectHourly;
    private final String selectDataFrom;

    public StatsRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.selectRate = sql.get("seat/select-stats-rate");
        this.selectHourly = sql.get("seat/select-stats-hourly");
        this.selectDataFrom = sql.get("seat/select-data-from");
    }

    public RateRow rate(List<Integer> floorIds, DateRange r, String zone, int bizStart, int bizEnd) {
        return jdbc.sql(selectRate)
                .param("floorIds", floorIds)
                .param("fromTs", r.fromTs())
                .param("toTs", r.toTs())
                .param("zone", zone)
                .param("bizStart", bizStart)
                .param("bizEnd", bizEnd)
                .query(RateRow.class).single();
    }

    public List<HourlyUsage> hourly(List<Integer> floorIds, DateRange r, String zone, int samplesPerHour) {
        return jdbc.sql(selectHourly)
                .param("floorIds", floorIds)
                .param("fromTs", r.fromTs())
                .param("toTs", r.toTs())
                .param("zone", zone)
                .param("samplesPerHour", samplesPerHour)
                .query(HourlyUsage.class).list();
    }

    public OffsetDateTime dataFrom(String spaceType) {
        return jdbc.sql(selectDataFrom).param("spaceType", spaceType).query(OffsetDateTime.class).optional().orElse(null);
    }
}
