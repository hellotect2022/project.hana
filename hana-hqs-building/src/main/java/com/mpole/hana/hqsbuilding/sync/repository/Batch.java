package com.mpole.hana.hqsbuilding.sync.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.sql.Statement;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Function;

/** 배치 실행 헬퍼. 500건씩 끊어 보낸다. */
final class Batch {

    static final int CHUNK = 500;

    private Batch() {
    }

    /** @return 영향 행 수 합 (드라이버가 SUCCESS_NO_INFO 를 주면 1로 계산) */
    static <T> int run(NamedParameterJdbcTemplate jdbc, String sql, List<T> rows, Function<T, SqlParameterSource> mapper) {
        int total = 0;
        for (int i = 0; i < rows.size(); i += CHUNK) {
            List<T> chunk = rows.subList(i, Math.min(i + CHUNK, rows.size()));
            SqlParameterSource[] params = chunk.stream().map(mapper).toArray(SqlParameterSource[]::new);
            for (int c : jdbc.batchUpdate(sql, params)) {
                total += c == Statement.SUCCESS_NO_INFO ? 1 : Math.max(c, 0);
            }
        }
        return total;
    }

    /** timestamptz 파라미터 (null 도 타입을 명시해 넣는다) */
    static MapSqlParameterSource ts(MapSqlParameterSource p, String name, OffsetDateTime v) {
        return p.addValue(name, v, Types.TIMESTAMP_WITH_TIMEZONE);
    }
}
