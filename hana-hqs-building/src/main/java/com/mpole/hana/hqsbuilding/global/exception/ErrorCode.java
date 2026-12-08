package com.mpole.hana.hqsbuilding.global.exception;

import org.springframework.http.HttpStatus;

/**
 * 에러 코드 계약. 공통 코드는 {@link CommonErrorCode}, 프로젝트 · 도메인 코드는 이 인터페이스를 구현하는 enum 을 따로 둔다.
 *
 * <p>번호 범위 (mpole API 표준 §5)
 * <ul>
 *   <li>1000~1999 공통 — 10xx 요청 · 11xx 인증 · 12xx 리소스 · 19xx 서버</li>
 *   <li>2000~2999 이 프로젝트 (도메인별 enum)</li>
 * </ul>
 * 코드 이름과 번호는 한 번 쓰면 바꾸거나 재사용하지 않는다.
 */
public interface ErrorCode {

    /** 앱 분기용 문자 코드. 보통 enum 이름. */
    String code();

    /** 화면 표시 · 문의용 번호. */
    int no();

    HttpStatus status();

    /** 기본 메시지. 예외를 던질 때 더 구체적인 메시지로 바꿀 수 있다. */
    String message();
}
