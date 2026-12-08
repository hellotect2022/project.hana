package com.mpole.hana.hqsbuilding.partner;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Partner 토큰 캐시 · 재발급.
 *
 * <ul>
 *   <li>로그인 {@code POST /api/v1/login/external} → {@code data} = JWT (유효 24h, 실측)</li>
 *   <li>만료 시각은 JWT payload 의 {@code exp} 를 서명 검증 없이 읽는다(만료 시각 확인 용도뿐)</li>
 *   <li>만료 {@code token-refresh-before} 전이면 재발급. 동시 요청은 ReentrantLock 으로 1회만 발급
 *       (Virtual Thread pinning 방지로 synchronized 대신 Lock)</li>
 *   <li>토큰 값은 로그에 남기지 않는다</li>
 * </ul>
 */
@Slf4j
@Component
public class PartnerTokenManager {

    static final String LOGIN_PATH = "/api/v1/login/external";

    private final PartnerHttp http;
    private final PartnerProperties props;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();

    private volatile String token;
    private volatile Instant expiresAt = Instant.EPOCH;

    @Autowired
    public PartnerTokenManager(PartnerHttp http, PartnerProperties props, ObjectMapper mapper) {
        this(http, props, mapper, Clock.systemUTC());
    }

    PartnerTokenManager(PartnerHttp http, PartnerProperties props, ObjectMapper mapper, Clock clock) {
        this.http = http;
        this.props = props;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** 유효한 토큰. 없거나 곧 만료되면 재발급. */
    public String get() {
        String current = token;
        if (current != null && isFresh()) {
            return current;
        }
        lock.lock();
        try {
            if (token == null || !isFresh()) {
                login();
            }
            return token;
        } finally {
            lock.unlock();
        }
    }

    /** 401 을 받은 토큰을 버린다. 그 사이 다른 스레드가 새로 받았으면 건드리지 않는다. */
    public void invalidate(String usedToken) {
        lock.lock();
        try {
            if (usedToken != null && usedToken.equals(token)) {
                token = null;
                expiresAt = Instant.EPOCH;
            }
        } finally {
            lock.unlock();
        }
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    private boolean isFresh() {
        return clock.instant().plus(props.tokenRefreshBefore()).isBefore(expiresAt);
    }

    private void login() {
        if (!props.hasCredentials()) {
            throw new PartnerException(PartnerErrorCode.PARTNER_NOT_CONFIGURED,
                    "app.partner.client-id / client-value 설정이 비어 있습니다 (application-*.yml).", (Integer) null);
        }
        String body;
        try {
            body = mapper.writeValueAsString(Map.of("clientId", props.clientId(), "clientValue", props.clientValue()));
        } catch (JsonProcessingException e) {
            throw new PartnerException(PartnerErrorCode.PARTNER_BAD_RESPONSE, "로그인 본문 생성 실패", e);
        }
        PartnerHttp.Raw raw = http.exchange(HttpMethod.POST, LOGIN_PATH, body, null);
        if (!raw.ok()) {
            throw new PartnerException(PartnerErrorCode.PARTNER_AUTH_FAILED,
                    "로그인 실패 HTTP " + raw.status() + " : " + PartnerApiClient.summarize(raw.body()), raw.status());
        }
        JsonNode node = PartnerApiClient.parse(mapper, raw.body());
        String code = node.path("code").asText("");
        String jwt = node.path("data").asText("");
        if (!PartnerApiClient.OK_CODE.equals(code) || jwt.isBlank()) {
            throw new PartnerException(PartnerErrorCode.PARTNER_AUTH_FAILED,
                    "로그인 응답 비정상 code=" + code + " message=" + node.path("message").asText(""), raw.status());
        }
        this.expiresAt = readExp(jwt);
        this.token = jwt;
        log.info("[PARTNER] 토큰 발급 — 만료 {}", expiresAt);
    }

    /** JWT payload 의 exp(초). 읽지 못하면 보수적으로 1시간 뒤로 둔다. */
    Instant readExp(String jwt) {
        try {
            String[] parts = jwt.split("\\.");
            byte[] json = Base64.getUrlDecoder().decode(parts[1]);
            long exp = mapper.readTree(new String(json, StandardCharsets.UTF_8)).path("exp").asLong(0);
            if (exp > 0) {
                return Instant.ofEpochSecond(exp);
            }
        } catch (RuntimeException | JsonProcessingException e) {
            log.warn("[PARTNER] 토큰 exp 해석 실패 — 1시간 유효로 간주: {}", e.getMessage());
        }
        return clock.instant().plusSeconds(3600);
    }
}
