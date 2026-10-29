package com.mpole.hana.digitaltwin.realtime.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * 장비 실시간 값 이력 보존 삭제 (2026-10-28) — 보관 일수는 로그 보관 정책 DEVICE_VALUE_HISTORY.
 *
 * <p>{@code tbl_device_value_history} 는 TimescaleDB 하이퍼테이블(하루 단위 청크)이라 DELETE 대신 {@code drop_chunks} 로
 * 기준 시각보다 <b>통째로 오래된 청크</b>만 버린다. 행을 하나씩 지우지 않아 빠르고, 압축된 청크도 그대로 버려진다.
 * 기준일이 걸친 청크는 다음 날 지워지므로 최대 하루치가 더 남는다.</p>
 *
 * <p>트랜잭션 밖에서 돈다 — 하이퍼테이블 전환(2026-10-28 SQL) 전이면 실패하는데, 그게 다른 로그 정리를 되돌리지 않게.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceValueHistoryPurgeService {

    private static final String DROP_SQL =
            "SELECT count(*) FROM drop_chunks('tbl_device_value_history', older_than => CAST(:cutoff AS timestamptz))";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /** @return 버린 청크 수(하루 1개). 실패하면 -1 */
    public int purgeBefore(OffsetDateTime cutoff) {
        try {
            Integer dropped = jdbcTemplate.queryForObject(DROP_SQL, Map.of("cutoff", cutoff), Integer.class);
            int n = dropped == null ? 0 : dropped;
            log.info("[ValueHistoryPurge] {} 이전 청크 {}개 삭제", cutoff, n);
            return n;
        } catch (Exception e) {
            log.error("[ValueHistoryPurge] 삭제 실패(하이퍼테이블 전환 SQL 을 실행했는지 확인): {}", e.getMessage());
            return -1;
        }
    }
}
