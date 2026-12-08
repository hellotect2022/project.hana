package com.mpole.hana.hqsbuilding.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "잡 실행 결과 (수동 트리거 응답)")
public record SyncRunResponse(
        @Schema(description = "잡 이름", example = "MASTER_SEAT") String jobName,
        @Schema(description = "결과 SUCCESS·FAIL·SKIP(이미 실행 중)", example = "SUCCESS") String status,
        @Schema(description = "Partner 응답 건수", example = "2965") Integer fetched,
        @Schema(description = "저장 건수", example = "2965") Integer upserted,
        @Schema(description = "소프트 삭제 건수", example = "0") Integer deleted,
        @Schema(description = "실패·경고 메시지", example = "null") String message
) {
}
