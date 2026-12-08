package com.mpole.hana.hqsbuilding.global.exception;

import org.springframework.http.HttpStatus;

/** 공통 에러 코드 1000~1999. 새 코드는 같은 대역 끝에 추가하고, 기존 번호는 바꾸지 않는다. */
public enum CommonErrorCode implements ErrorCode {

    // ── 10xx 요청 ──
    INVALID_REQUEST(1000, HttpStatus.BAD_REQUEST, "잘못된 요청입니다."),
    VALIDATION_ERROR(1001, HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    MALFORMED_REQUEST(1002, HttpStatus.BAD_REQUEST, "요청 본문을 읽을 수 없습니다."),
    MISSING_PARAMETER(1003, HttpStatus.BAD_REQUEST, "필수 파라미터가 없습니다."),
    TYPE_MISMATCH(1004, HttpStatus.BAD_REQUEST, "파라미터 형식이 올바르지 않습니다."),
    METHOD_NOT_ALLOWED(1005, HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 HTTP 메서드입니다."),
    UNSUPPORTED_MEDIA_TYPE(1006, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 Content-Type 입니다."),

    // ── 11xx 인증 · 인가 ──
    UNAUTHORIZED(1100, HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    ACCESS_DENIED(1101, HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

    // ── 12xx 리소스 ──
    NOT_FOUND(1200, HttpStatus.NOT_FOUND, "요청한 경로를 찾을 수 없습니다."),
    RESOURCE_NOT_FOUND(1201, HttpStatus.NOT_FOUND, "대상을 찾을 수 없습니다."),
    DUPLICATE_RESOURCE(1202, HttpStatus.CONFLICT, "이미 존재합니다."),
    INVALID_STATE(1203, HttpStatus.CONFLICT, "현재 상태에서는 처리할 수 없습니다."),
    DATA_INTEGRITY_VIOLATION(1204, HttpStatus.CONFLICT, "데이터 제약 조건에 맞지 않습니다."),

    // ── 19xx 서버 ──
    INTERNAL_ERROR(1900, HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),
    DATABASE_ERROR(1901, HttpStatus.INTERNAL_SERVER_ERROR, "데이터 처리 중 오류가 발생했습니다."),
    DB_UNAVAILABLE(1902, HttpStatus.SERVICE_UNAVAILABLE, "데이터베이스에 연결할 수 없습니다.");

    private final int no;
    private final HttpStatus status;
    private final String message;

    CommonErrorCode(int no, HttpStatus status, String message) {
        this.no = no;
        this.status = status;
        this.message = message;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int no() {
        return no;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String message() {
        return message;
    }
}
