package com.mpole.hana.hqsbuilding.global.config;

import com.mpole.hana.hqsbuilding.global.filter.RequestIdFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 다른 출처(프론트 개발 서버 등)에서 브라우저로 API 를 호출할 수 있게 한다.
 *
 * <p>허용 출처는 {@code app.cors.allowed-origin-patterns} 설정으로만 정한다 (프로필 · 환경변수 {@code CORS_ALLOWED_ORIGINS}).
 * 비어 있으면 아무 출처도 허용하지 않는다.
 *
 * <p>나중에 Spring Security 를 넣으면 Security 필터가 먼저 돌므로 {@code http.cors(...)} 도 켜야 한다.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CorsProperties.class)
@RequiredArgsConstructor
public class CorsConfig implements WebMvcConfigurer {

    private final CorsProperties props;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (props.allowedOriginPatterns().isEmpty()) {
            log.info("CORS: 허용 출처 없음 (같은 출처 요청만)");
            return;
        }
        log.info("CORS 허용 출처: {}", props.allowedOriginPatterns());
        registry.addMapping("/**")
                .allowedOriginPatterns(props.allowedOriginPatterns().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders(RequestIdFilter.HEADER)   // 브라우저 JS 가 X-Request-Id 응답 헤더를 읽을 수 있게
                .allowCredentials(true)
                .maxAge(3600);
    }
}
