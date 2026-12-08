package com.mpole.hana.hqsbuilding.global.exception;

import lombok.Getter;

/**
 * 서비스 계층에서 던지는 예외. {@link GlobalExceptionHandler} 가 {@link ErrorCode} 의 HTTP 상태 · 코드로 응답한다.
 *
 * <pre>
 * throw new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "장비를 찾을 수 없습니다. id=" + id);
 * </pre>
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }
}
