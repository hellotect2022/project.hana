package com.mpole.hana.hqsbuilding.sync.repository;

import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import com.mpole.hana.hqsbuilding.sync.dto.SyncLogResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

/** tbl_sync_log 기록·조회. 잡 트랜잭션과 무관하게 즉시 커밋된다(자동 커밋). */
@Repository
public class SyncLogRepository {

    private final JdbcClient jdbc;
    private final String insert;
    private final String finish;
    private final String selectRecent;

    public SyncLogRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.insert = sql.get("sync/log/insert");
        this.finish = sql.get("sync/log/finish");
        this.selectRecent = sql.get("sync/log/select-recent");
    }

    public long start(String jobName, OffsetDateTime startedAt, String status) {
        return jdbc.sql(insert)
                .param("jobName", jobName)
                .param("startedAt", startedAt)
                .param("status", status)
                .query(Long.class)
                .single();
    }

    public void finish(long id, OffsetDateTime endedAt, String status, Integer fetched, Integer upserted,
                       Integer deleted, Integer httpStatus, String message) {
        jdbc.sql(finish)
                .param("syncLogId", id)
                .param("endedAt", endedAt)
                .param("status", status)
                .param("fetchedCount", fetched)
                .param("upsertedCount", upserted)
                .param("deletedCount", deleted)
                .param("httpStatus", httpStatus)
                .param("message", truncate(message))
                .update();
    }

    public List<SyncLogResponse> findRecent(String jobName, int size) {
        return jdbc.sql(selectRecent)
                .param("jobName", jobName)
                .param("size", size)
                .query(SyncLogResponse.class)
                .list();
    }

    private static String truncate(String s) {
        return s == null || s.length() <= 1000 ? s : s.substring(0, 997) + "...";
    }
}
