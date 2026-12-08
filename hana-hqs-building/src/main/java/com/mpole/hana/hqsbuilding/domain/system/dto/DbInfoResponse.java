package com.mpole.hana.hqsbuilding.domain.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** SQL 컬럼 snake_case → record 필드 camelCase 는 JdbcClient 가 자동 매핑한다 (server_time → serverTime). */
public record DbInfoResponse(
        @Schema(description = "현재 DB 이름", example = "app") String database,
        @Schema(description = "DB 버전 문자열", example = "PostgreSQL 17.9 on x86_64-windows, compiled by msvc-19.44.35223, 64-bit") String version,
        @Schema(description = "DB 서버 시각", example = "2026-11-06T14:47:14.296+09:00") OffsetDateTime serverTime
) {
}
