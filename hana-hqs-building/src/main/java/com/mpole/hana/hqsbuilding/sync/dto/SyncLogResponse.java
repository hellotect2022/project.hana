package com.mpole.hana.hqsbuilding.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "동기화 실행 로그 1건")
public record SyncLogResponse(
        @Schema(description = "로그 ID", example = "1024") Long syncLogId,
        @Schema(description = "잡 이름", example = "USAGE_SEAT") String jobName,
        @Schema(description = "시작 시각", example = "2026-12-02T14:05:00+09:00") OffsetDateTime startedAt,
        @Schema(description = "종료 시각 (실행 중이면 null)", example = "2026-12-02T14:05:01.234+09:00") OffsetDateTime endedAt,
        @Schema(description = "결과 RUNNING·SUCCESS·FAIL·SKIP", example = "SUCCESS") String status,
        @Schema(description = "Partner 응답 건수", example = "45") Integer fetchedCount,
        @Schema(description = "저장 건수", example = "36") Integer upsertedCount,
        @Schema(description = "소프트 삭제 건수", example = "0") Integer deletedCount,
        @Schema(description = "실패 시 Partner HTTP 상태", example = "401") Integer httpStatus,
        @Schema(description = "실패·경고 메시지", example = "HTTP 504 /inbound/device/api/v1/hqs/seats : (JSON 아닌 응답 — HTML 497자)") String message
) {
}
