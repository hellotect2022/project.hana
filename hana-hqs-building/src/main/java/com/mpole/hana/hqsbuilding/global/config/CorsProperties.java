package com.mpole.hana.hqsbuilding.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * CORS 허용 출처 (mpole API 표준 §8).
 *
 * @param allowedOriginPatterns 허용할 출처 패턴. 예: {@code http://localhost:*}, {@code https://*.example.com}.
 *                              비어 있으면 다른 출처의 브라우저 호출을 허용하지 않는다. {@code *} 전체 허용은 쓰지 않는다.
 */
@ConfigurationProperties("app.cors")
public record CorsProperties(List<String> allowedOriginPatterns) {

    public CorsProperties {
        allowedOriginPatterns = allowedOriginPatterns == null ? List.of()
                : allowedOriginPatterns.stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
}
