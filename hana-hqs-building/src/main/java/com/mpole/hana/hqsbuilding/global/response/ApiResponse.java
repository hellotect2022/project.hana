package com.mpole.hana.hqsbuilding.global.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mpole.hana.hqsbuilding.global.exception.ErrorCode;
import com.mpole.hana.hqsbuilding.global.filter.RequestIdFilter;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 모든 API 의 공통 응답 형식 (mpole API 표준 §4).
 *
 * <pre>
 * 성공: { "success": true,  "data": {...}, "message": "...", "requestId": "..." }
 * 실패: { "success": false, "error": { "code": "VALIDATION_ERROR", "no": 1001, "message": "...", "fields": [...] }, "requestId": "..." }
 * </pre>
 * null 인 필드는 응답에서 빠진다.
 *
 * <p>{@code @Schema} 는 API 문서 전용 (Jackson 응답에는 영향 없음).
 * {@code error} 는 문서에서 숨긴다 — 성공 예시에 섞이지 않게. 실패 모양은 문서의 ApiErrorResponse · 상단 "공통 응답 형식" 에 있다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        @Schema(description = "성공 여부", example = "true") boolean success,
        @Schema(description = "응답 데이터 (실패면 없음)") T data,
        @Schema(description = "부가 메시지 (선택, 보통 없음)", example = "성공했습니다.") String message,
        @Schema(hidden = true) ErrorBody error,
        @Schema(description = "요청 추적 ID — 응답 헤더 X-Request-Id 와 같다. 문의 · 로그 검색용", example = "a8916a1583ed4bc9") String requestId
) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, null, RequestIdFilter.currentId());
    }

    public static <T> ApiResponse<T> ok(T data, String message) {
        return new ApiResponse<>(true, data, message, null, RequestIdFilter.currentId());
    }

    /** 돌려줄 데이터가 없는 성공 (삭제 등). */
    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(true, null, null, null, RequestIdFilter.currentId());
    }

    public static ApiResponse<Void> fail(ErrorCode code) {
        return fail(code, code.message(), List.of());
    }

    public static ApiResponse<Void> fail(ErrorCode code, String message) {
        return fail(code, message, List.of());
    }

    public static ApiResponse<Void> fail(ErrorCode code, String message, List<FieldErrorDetail> fields) {
        ErrorBody body = new ErrorBody(code.code(), code.no(), message, fields.isEmpty() ? null : fields);
        return new ApiResponse<>(false, null, null, body, RequestIdFilter.currentId());
    }

    /**
     * @param code    앱이 분기하는 문자 코드 (이름 불변)
     * @param no      화면 표시 · 문의 · 로그 검색용 번호
     * @param message 사람용 메시지
     * @param fields  입력 검증 실패 시 필드별 사유
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ErrorBody(
            @Schema(description = "앱이 분기하는 문자 코드 (이름 불변)", example = "VALIDATION_ERROR") String code,
            @Schema(description = "화면 표시 · 문의용 번호", example = "1001") int no,
            @Schema(description = "사람용 메시지", example = "입력값이 올바르지 않습니다.") String message,
            @Schema(description = "입력 검증 실패일 때만 — 필드별 사유") List<FieldErrorDetail> fields
    ) {
    }

    public record FieldErrorDetail(
            @Schema(description = "필드 · 파라미터 이름", example = "name") String field,
            @Schema(description = "실패 사유", example = "공백일 수 없습니다") String reason
    ) {
    }
}
