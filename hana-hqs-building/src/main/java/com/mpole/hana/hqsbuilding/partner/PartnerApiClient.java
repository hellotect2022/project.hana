package com.mpole.hana.hqsbuilding.partner;

import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * 현대오토에버 HQS Partner API 조회 클라이언트.
 *
 * <p>공통 처리
 * <ul>
 *   <li>성공 = HTTP 200 + {@code code == "IF000"} → {@code data.items} 반환</li>
 *   <li>401(IF220 토큰 없음 · IF243 토큰 오류/만료) → 토큰 버리고 재발급 후 <b>1회만</b> 재시도</li>
 *   <li>그 외 비정상 → {@link PartnerException} (잡 단위로 sync_log FAIL 기록)</li>
 *   <li>조회는 전부 전체 조회(floorId 생략) — 페이징 없음, 전체 좌석도 ~1초(실측)</li>
 * </ul>
 */
@Slf4j
@Component
public class PartnerApiClient {

    static final String OK_CODE = "IF000";
    private static final String HQS = "/inbound/device/api/v1/hqs";
    private static final String EMPTY_BODY = "{}";   // 본문 없는 POST 는 400 (실측)

    public static final String PATH_FLOORS = HQS + "/floors";
    public static final String PATH_SEATS = HQS + "/seats";
    public static final String PATH_SEAT_USAGE = HQS + "/seats/usage";
    public static final String PATH_ROOMS = HQS + "/rooms";
    public static final String PATH_ROOM_USAGE = HQS + "/rooms/usage";
    public static final String PATH_LOCKERS = HQS + "/lockers";   // Postman 컬렉션엔 URL 공란 — 실측으로 확인한 경로
    public static final String PATH_LOCKER_USAGE = HQS + "/lockers/usage";
    public static final String PATH_WELFARE = HQS + "/facility/welfare/info";
    public static final String PATH_PROGRAMS = HQS + "/facility/programs/info";
    public static final String PATH_RESERVATIONS = HQS + "/facility/reservations/info";
    public static final String PATH_CONGESTION = HQS + "/cctv/congestion";

    private final PartnerHttp http;
    private final PartnerTokenManager tokens;
    private final ObjectMapper mapper;

    public PartnerApiClient(PartnerHttp http, PartnerTokenManager tokens, ObjectMapper mapper) {
        this.http = http;
        this.tokens = tokens;
        this.mapper = mapper;
    }

    // ── 엔드포인트 ──

    public List<FloorItem> floors() { return items(call(HttpMethod.GET, PATH_FLOORS), FloorItem.class); }
    public List<SeatItem> seats() { return items(call(HttpMethod.POST, PATH_SEATS), SeatItem.class); }
    public List<SeatUsageItem> seatUsage() { return items(call(HttpMethod.POST, PATH_SEAT_USAGE), SeatUsageItem.class); }
    public List<RoomItem> rooms() { return items(call(HttpMethod.POST, PATH_ROOMS), RoomItem.class); }
    public List<LockerItem> lockers() { return items(call(HttpMethod.POST, PATH_LOCKERS), LockerItem.class); }
    public List<WelfareItem> welfare() { return items(call(HttpMethod.POST, PATH_WELFARE), WelfareItem.class); }
    public List<ProgramGroupItem> programs() { return items(call(HttpMethod.POST, PATH_PROGRAMS), ProgramGroupItem.class); }
    public List<ReservationGroupItem> reservations() { return items(call(HttpMethod.POST, PATH_RESERVATIONS), ReservationGroupItem.class); }
    public List<CongestionItem> congestion() { return items(call(HttpMethod.POST, PATH_CONGESTION), CongestionItem.class); }

    /** 구조 미정 API — 원문과 건수만 (Gap R1·L1). */
    public RawPage raw(String path) {
        Called c = callRaw(HttpMethod.POST, path);
        return new RawPage(c.node().path("data").path("totalCount").asInt(0), c.body());
    }

    // ── 공통 ──

    private record Called(JsonNode node, String body) {
    }

    private JsonNode call(HttpMethod method, String path) {
        return callRaw(method, path).node();
    }

    private Called callRaw(HttpMethod method, String path) {
        String body = method == HttpMethod.POST ? EMPTY_BODY : null;
        String token = tokens.get();
        PartnerHttp.Raw raw = http.exchange(method, path, body, token);
        if (raw.status() == 401) {
            log.info("[PARTNER] 401 {} → 토큰 재발급 후 재시도 ({})", path, summarize(raw.body()));
            tokens.invalidate(token);
            raw = http.exchange(method, path, body, tokens.get());
            if (raw.status() == 401) {
                throw new PartnerException(PartnerErrorCode.PARTNER_AUTH_FAILED,
                        "재발급 후에도 401 " + path + " : " + summarize(raw.body()), 401);
            }
        }
        if (!raw.ok()) {
            throw new PartnerException(PartnerErrorCode.PARTNER_HTTP_ERROR,
                    "HTTP " + raw.status() + " " + path + " : " + summarize(raw.body()), raw.status());
        }
        JsonNode node = parse(mapper, raw.body());
        String code = node.path("code").asText("");
        if (!OK_CODE.equals(code)) {
            throw new PartnerException(PartnerErrorCode.PARTNER_UNEXPECTED_CODE,
                    "code=" + code + " message=" + node.path("message").asText("") + " " + path, raw.status());
        }
        return new Called(node, raw.body());
    }

    private <T> List<T> items(JsonNode node, Class<T> type) {
        JsonNode data = node.path("data");
        JsonNode items = data.path("items");
        if (!items.isArray()) {
            throw new PartnerException(PartnerErrorCode.PARTNER_BAD_RESPONSE, "data.items 없음", 200);
        }
        int total = data.path("totalCount").asInt(-1);
        if (total >= 0 && total != items.size()) {
            log.warn("[PARTNER] totalCount({}) ≠ items({})", total, items.size());
        }
        try {
            JavaType listType = mapper.getTypeFactory().constructCollectionType(List.class, type);
            return mapper.convertValue(items, listType);
        } catch (IllegalArgumentException e) {   // Jackson 2: convertValue 실패는 IllegalArgumentException
            throw new PartnerException(PartnerErrorCode.PARTNER_BAD_RESPONSE,
                    type.getSimpleName() + " 변환 실패: " + e.getMessage(), e);
        }
    }

    static JsonNode parse(ObjectMapper mapper, String body) {
        try {
            return mapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new PartnerException(PartnerErrorCode.PARTNER_BAD_RESPONSE,
                    "JSON 아님: " + summarize(body), e);
        }
    }

    /** 로그·메시지용 본문 요약 — HTML(nginx 오류 페이지 등)은 짧게. */
    static String summarize(String body) {
        if (body == null || body.isBlank()) {
            return "(본문 없음)";
        }
        String s = body.strip();
        if (s.startsWith("<")) {
            return "(JSON 아닌 응답 — HTML " + s.length() + "자)";
        }
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
