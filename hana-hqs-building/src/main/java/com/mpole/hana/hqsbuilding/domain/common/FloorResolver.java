package com.mpole.hana.hqsbuilding.domain.common;

import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * floor 파라미터(tbl_floor_display.floor_code) → Partner floor_id 목록.
 * ALL(전층) = 화면에 보이는 층 중 원본 층이 연결된 전부. 없는 코드는 404.
 */
@Component
public class FloorResolver {

    public static final String ALL = "ALL";

    /** select-floor-display-by-code.sql 행 */
    public record Row(String floorCode, Integer partnerFloorId) {
    }

    private final JdbcClient jdbc;
    private final String selectAll;
    private final String selectOne;

    public FloorResolver(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.selectAll = sql.get("common/select-visible-partner-floor-ids");
        this.selectOne = sql.get("common/select-floor-display-by-code");
    }

    public FloorScope resolve(String floorCode) {
        String code = floorCode == null || floorCode.isBlank() ? ALL : floorCode.trim().toUpperCase();
        if (ALL.equals(code)) {
            return new FloorScope(ALL, jdbc.sql(selectAll).query(Integer.class).list());
        }
        Row row = jdbc.sql(selectOne).param("floorCode", code).query(Row.class).optional()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "층 코드가 없습니다: " + code));
        return new FloorScope(row.floorCode(), row.partnerFloorId() == null ? List.of() : List.of(row.partnerFloorId()));
    }
}
