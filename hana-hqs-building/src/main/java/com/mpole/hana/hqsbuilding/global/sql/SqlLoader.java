package com.mpole.hana.hqsbuilding.global.sql;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code classpath:sql/**}/*.sql} 을 시작할 때 한 번 읽어 메모리에 둔다.
 *
 * <p>규칙 (mpole API 표준 ADR-003)
 * <ul>
 *   <li>한 파일에 쿼리 하나. 경로 = 키: {@code sql/system/select-db-info.sql} → {@code "system/select-db-info"}</li>
 *   <li>파라미터는 이름 기반 {@code :name} (JdbcClient). Rust sqlx 로 옮길 때는 {@code $1, $2} 로 바꾼다.</li>
 *   <li>Repository 는 필드 초기화 시점에 {@link #get(String)} 을 호출한다 → 파일이 없으면 <b>서버 시작이 실패</b>한다.</li>
 * </ul>
 */
@Slf4j
@Component
public class SqlLoader {

    private static final String ROOT = "sql/";
    private final Map<String, String> queries;

    public SqlLoader() {
        this.queries = loadAll();
        log.info("SQL 파일 {}개 로드", queries.size());
    }

    public String get(String key) {
        String sql = queries.get(key);
        if (sql == null) {
            throw new IllegalStateException("SQL 파일 없음: " + ROOT + key + ".sql");
        }
        return sql;
    }

    private static Map<String, String> loadAll() {
        Map<String, String> map = new TreeMap<>();
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:" + ROOT + "**/*.sql");
            for (Resource resource : resources) {
                String url = resource.getURL().toString();
                int start = url.lastIndexOf("/" + ROOT) + 1 + ROOT.length();
                String key = url.substring(start, url.length() - ".sql".length());
                String sql = resource.getContentAsString(StandardCharsets.UTF_8).strip();
                if (map.put(key, sql) != null) {
                    throw new IllegalStateException("SQL 키 중복: " + key);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("SQL 파일 로드 실패", e);
        }
        return Map.copyOf(map);
    }
}
