package com.mpole.hana.hqsbuilding.domain.system.repository;

import com.mpole.hana.hqsbuilding.domain.system.dto.DbInfoResponse;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Repository 작성 예시.
 *
 * <pre>
 * // 단건 + 이름 파라미터
 * jdbc.sql(selectById).param("id", id).query(DeviceResponse.class).optional();
 * // 목록
 * jdbc.sql(selectList).param("limit", size).query(DeviceResponse.class).list();
 * // 변경 (영향 행 수 반환)
 * jdbc.sql(update).param("id", id).param("name", name).update();
 * </pre>
 */
@Repository
public class SystemRepository {

    private final JdbcClient jdbc;
    private final String selectDbInfo;

    public SystemRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.selectDbInfo = sql.get("system/select-db-info");
    }

    public DbInfoResponse findDbInfo() {
        return jdbc.sql(selectDbInfo)
                .query(DbInfoResponse.class)
                .single();
    }
}
