package com.mpole.hana.hqsbuilding.partner;

import com.mpole.hana.hqsbuilding.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Partner API 연동 에러 3000~3099 (프로젝트 대역 3000~3999 — llm-wiki 등록부).
 * 코드 이름·번호는 한 번 쓰면 바꾸지 않는다.
 */
public enum PartnerErrorCode implements ErrorCode {

    PARTNER_NOT_CONFIGURED(3000, HttpStatus.SERVICE_UNAVAILABLE, "Partner API 접속 정보가 설정되지 않았습니다."),
    PARTNER_UNREACHABLE(3001, HttpStatus.BAD_GATEWAY, "Partner API 에 연결할 수 없습니다."),
    PARTNER_AUTH_FAILED(3002, HttpStatus.BAD_GATEWAY, "Partner API 인증에 실패했습니다."),
    PARTNER_HTTP_ERROR(3003, HttpStatus.BAD_GATEWAY, "Partner API 가 오류 상태를 응답했습니다."),
    PARTNER_UNEXPECTED_CODE(3004, HttpStatus.BAD_GATEWAY, "Partner API 응답 코드가 정상(IF000)이 아닙니다."),
    PARTNER_BAD_RESPONSE(3005, HttpStatus.BAD_GATEWAY, "Partner API 응답을 해석할 수 없습니다.");

    private final int no;
    private final HttpStatus status;
    private final String message;

    PartnerErrorCode(int no, HttpStatus status, String message) {
        this.no = no;
        this.status = status;
        this.message = message;
    }

    @Override public String code() { return name(); }
    @Override public int no() { return no; }
    @Override public HttpStatus status() { return status; }
    @Override public String message() { return message; }
}
