package com.mpole.hana.hqsbuilding.global.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 요청마다 requestId 를 정한다 (mpole API 표준 §9).
 * <ul>
 *   <li>요청 헤더 {@code X-Request-Id} 가 있고 형식이 맞으면 그대로, 없으면 새로 만든다.</li>
 *   <li>MDC {@code requestId} → 로그 줄마다 찍힌다 (application.yml {@code logging.pattern.correlation}).</li>
 *   <li>응답 헤더 {@code X-Request-Id} 와 응답 본문 {@code requestId} 에 같은 값이 실린다.</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    public static String currentId() {
        return MDC.get(MDC_KEY);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // /error 재디스패치면 처음 요청 때 응답 헤더에 실은 값을 다시 쓴다
        String already = response.getHeader(HEADER);
        String incoming = request.getHeader(HEADER);
        String requestId = already != null ? already
                : incoming != null && VALID.matcher(incoming).matches() ? incoming
                : UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    /** /error 재디스패치 때도 MDC 를 다시 채워 에러 응답에 requestId 가 실리게 한다. */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }
}
