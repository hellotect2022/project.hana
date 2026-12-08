package com.mpole.hana.hqsbuilding.domain.common;

import com.mpole.hana.hqsbuilding.domain.common.dto.CommonDto.*;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Repository
public class CommonRepository {

    private final JdbcClient jdbc;
    private final String selectFloors;
    private final String selectSyncStatus;
    private final String selectLastSuccess;
    private final String selectCodes;
    private final Map<SearchType, String> search = new EnumMap<>(SearchType.class);

    public CommonRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.selectFloors = sql.get("common/select-floors");
        this.selectSyncStatus = sql.get("common/select-sync-status");
        this.selectLastSuccess = sql.get("common/select-last-success");
        this.selectCodes = sql.get("common/select-codes");
        for (SearchType t : SearchType.values()) {
            search.put(t, sql.get("common/search-" + t.name().toLowerCase()));
        }
    }

    public List<FloorRow> findFloors() {
        return jdbc.sql(selectFloors).query(FloorRow.class).list();
    }

    public List<SyncStatusRow> findSyncStatus(OffsetDateTime since) {
        return jdbc.sql(selectSyncStatus).param("since", since).query(SyncStatusRow.class).list();
    }

    /** 잡의 마지막 성공 시각 (= 데이터 기준 시각). 없으면 null */
    public OffsetDateTime findLastSuccess(String jobName) {
        return jdbc.sql(selectLastSuccess).param("jobName", jobName).query(OffsetDateTime.class).optional().orElse(null);
    }

    public List<CodeResponse> findCodes(String group) {
        return jdbc.sql(selectCodes).param("codeGroup", group).query(CodeResponse.class).list();
    }

    public List<SearchRow> search(SearchType type, List<Integer> floorIds, String pattern, int size, int offset,
                                  LocalTime nowTime, int isoDow) {
        JdbcClient.StatementSpec spec = jdbc.sql(search.get(type))
                .param("floorIds", floorIds)
                .param("pattern", pattern)
                .param("size", size)
                .param("offset", offset);
        if (type == SearchType.FACILITY) {
            spec = spec.param("nowTime", nowTime).param("isoDow", isoDow);
        }
        return spec.query(SearchRow.class).list();
    }
}
