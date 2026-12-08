package com.mpole.hana.hqsbuilding.partner;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 현대오토에버 HQS Partner API 접속 설정 ({@code app.partner}).
 *
 * @param baseUrl            예 {@code http://100.78.173.16/partner-api} — 임시 라우터 주소, 정식 주소로 바뀔 예정
 * @param clientId           로그인 clientId (환경변수 PARTNER_CLIENT_ID)
 * @param clientValue        로그인 clientValue (환경변수 PARTNER_CLIENT_VALUE) — 로그 출력 금지
 * @param connectTimeout     연결 타임아웃
 * @param readTimeout        응답 타임아웃
 * @param tokenRefreshBefore 토큰 만료 이 시간 전에 미리 재발급
 */
@ConfigurationProperties("app.partner")
public record PartnerProperties(
        String baseUrl,
        String clientId,
        String clientValue,
        Duration connectTimeout,
        Duration readTimeout,
        Duration tokenRefreshBefore
) {
    public boolean hasCredentials() {
        return clientId != null && !clientId.isBlank() && clientValue != null && !clientValue.isBlank();
    }
}
