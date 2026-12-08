package com.mpole.hana.hqsbuilding.domain.system.dto;

import com.mpole.hana.hqsbuilding.global.exception.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

/** 에러 코드 한 건. */
public record ErrorCodeResponse(
        @Schema(description = "앱 분기용 문자 코드", example = "VALIDATION_ERROR") String code,
        @Schema(description = "화면 표시 · 문의용 번호", example = "1001") int no,
        @Schema(description = "HTTP 상태 코드", example = "400") int status,
        @Schema(description = "기본 메시지", example = "입력값이 올바르지 않습니다.") String message,
        @Schema(description = "정의된 enum 이름", example = "CommonErrorCode") String group
) {

    public static ErrorCodeResponse from(ErrorCode c) {
        return new ErrorCodeResponse(c.code(), c.no(), c.status().value(), c.message(), c.getClass().getSimpleName());
    }
}
