package com.mpole.hana.hqsbuilding.domain.common;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "순위 방향 — TOP=인기(많은 순) · BOTTOM=비인기(적은 순, 0건 포함)")
public enum RankOrder {
    TOP("DESC"), BOTTOM("ASC");

    private final String sql;

    RankOrder(String sql) {
        this.sql = sql;
    }

    /** SQL 의 {order} 치환값 (고정 문자열만) */
    public String sql() {
        return sql;
    }
}
