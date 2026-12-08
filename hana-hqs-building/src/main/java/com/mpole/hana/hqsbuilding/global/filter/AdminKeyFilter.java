package com.mpole.hana.hqsbuilding.global.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 관리 API({@code /api/v1/admin/**}) 보호 — 헤더 {@code X-Admin-Key} 가 {@code app.admin.api-key} 와 같아야 한다.
 *
 * <ul>
 *   <li>키가 설정되지 않았으면 관리 API 전부 403 (실수로 열린 채 배포되는 것 방지)</li>
 *   <li>헤더 없음·불일치 → 401</li>
 *   <li>응답 본문은 GlobalErrorController 가 ApiResponse 형식으로 만든다 (sendError)</li>
 * </ul>
 * 조회 API(/api/v1/** 나머지)는 무인증 + CORS 제한 (설계 결정 5).
 */
@Slf4j
@Component
public class AdminKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Admin-Key";
    private static final String PREFIX = "/api/v1/admin/";

    private final byte[] key;

    public AdminKeyFilter(@Value("${app.admin.api-key:}") String key) {
        this.key = key == null ? new byte[0] : key.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (key.length == 0) {
            log.warn("관리 API 거부 — ADMIN_API_KEY 미설정 {}", request.getRequestURI());
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        String given = request.getHeader(HEADER);
        if (given == null || !MessageDigest.isEqual(key, given.getBytes(StandardCharsets.UTF_8))) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(request, response);
    }
}
