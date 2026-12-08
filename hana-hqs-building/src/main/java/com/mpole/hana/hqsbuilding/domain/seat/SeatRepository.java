package com.mpole.hana.hqsbuilding.domain.seat;

import com.mpole.hana.hqsbuilding.domain.common.DateRange;
import com.mpole.hana.hqsbuilding.domain.common.RankOrder;
import com.mpole.hana.hqsbuilding.domain.seat.SeatDto.*;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class SeatRepository {

    private final JdbcClient jdbc;
    private final String selectSeats;
    private final String selectSummary;
    private final String selectSession;
    private final String selectRanking;

    public SeatRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.selectSeats = sql.get("seat/select-seats");
        this.selectSummary = sql.get("seat/select-summary");
        this.selectSession = sql.get("seat/select-stats-session");
        this.selectRanking = sql.get("seat/select-ranking");
    }

    public List<SeatItem> findSeats(List<Integer> floorIds) {
        return jdbc.sql(selectSeats).param("floorIds", floorIds).query(SeatItem.class).list();
    }

    public SummaryRow summary(List<Integer> floorIds) {
        return jdbc.sql(selectSummary).param("floorIds", floorIds).query(SummaryRow.class).single();
    }

    public SessionRow sessions(List<Integer> floorIds, DateRange r, int intervalMinutes) {
        return jdbc.sql(selectSession)
                .param("floorIds", floorIds)
                .param("fromDate", r.from())
                .param("toDate", r.to())
                .param("intervalMinutes", intervalMinutes)
                .query(SessionRow.class).single();
    }

    public List<RankRow> ranking(List<Integer> floorIds, DateRange r, RankOrder order, int limit) {
        return jdbc.sql(selectRanking.replace("{order}", order.sql()))
                .param("floorIds", floorIds)
                .param("fromDate", r.from())
                .param("toDate", r.to())
                .param("limit", limit)
                .query(RankRow.class).list();
    }
}
