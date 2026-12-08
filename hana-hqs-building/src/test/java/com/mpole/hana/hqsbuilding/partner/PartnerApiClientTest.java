package com.mpole.hana.hqsbuilding.partner;

import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * Partner 클라이언트 — 2026-12-02 실측 응답(src/test/resources/partner-samples)과
 * 실측 오류 형태(401 IF243, nginx 504 HTML)로 검증한다. 실제 서버 호출 없음.
 */
class PartnerApiClientTest {

    private static final String BASE = "http://partner.test/partner-api";

    private MockRestServiceServer server;
    private PartnerApiClient client;
    private PartnerTokenManager tokens;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        PartnerProperties props = new PartnerProperties(BASE, "test-client", "test-secret",
                Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofMinutes(10));
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();   // java.time (Boot 의 ObjectMapper 와 동일하게)
        PartnerHttp http = new PartnerHttp(builder.build());
        tokens = new PartnerTokenManager(http, props, mapper);
        client = new PartnerApiClient(http, tokens, mapper);
    }

    /** exp 만 담은 가짜 JWT (서명 검증 안 함) */
    private static String fakeJwt(long expEpochSec) {
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return enc.encodeToString("{\"alg\":\"HS256\"}".getBytes()) + "."
                + enc.encodeToString(("{\"sub\":\"test-client\",\"exp\":" + expEpochSec + "}").getBytes()) + ".sig";
    }

    private void expectLogin(String jwt) {
        server.expect(requestTo(BASE + "/api/v1/login/external"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.clientId").value("test-client"))
                .andRespond(withSuccess("{\"code\":\"IF000\",\"message\":\"ok\",\"data\":\"" + jwt + "\"}",
                        MediaType.APPLICATION_JSON));
    }

    private static String sample(String name) throws IOException {
        return new ClassPathResource("partner-samples/" + name).getContentAsString(StandardCharsets.UTF_8);
    }

    private static long inOneDay() {
        return OffsetDateTime.now().plusDays(1).toEpochSecond();
    }

    @Test
    void 층_조회는_GET_이고_토큰을_붙인다() throws IOException {
        String jwt = fakeJwt(inOneDay());
        expectLogin(jwt);
        server.expect(requestTo(BASE + PartnerApiClient.PATH_FLOORS))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + jwt))
                .andRespond(withSuccess(sample("floors.json"), MediaType.APPLICATION_JSON));

        List<FloorItem> floors = client.floors();

        assertThat(floors).hasSize(22);
        assertThat(floors).anySatisfy(f -> {
            assertThat(f.floorId()).isEqualTo(29);
            assertThat(f.floorName()).isEqualTo("B1");
        });
        server.verify();
    }

    @Test
    void 조회_POST_는_빈_JSON_본문을_보낸다_그리고_토큰은_재사용된다() throws IOException {
        expectLogin(fakeJwt(inOneDay()));   // 로그인은 한 번만
        server.expect(requestTo(BASE + PartnerApiClient.PATH_SEAT_USAGE))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string("{}"))
                .andRespond(withSuccess(sample("seats_usage.json"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_CONGESTION))
                .andRespond(withSuccess(sample("cctv_congestion.json"), MediaType.APPLICATION_JSON));

        List<SeatUsageItem> usage = client.seatUsage();
        List<CongestionItem> cong = client.congestion();

        assertThat(usage).hasSize(45);
        assertThat(usage.getFirst().departmentId()).startsWith("4");   // 문자열 유지
        assertThat(usage).anyMatch(u -> "000051265".equals(u.departmentId()));   // 앞자리 0 보존
        assertThat(cong).hasSize(24);
        assertThat(cong).anyMatch(c -> c.shareRateSum() != null && c.shareRateSum().scale() > 0);   // 2.5 같은 소수
        server.verify();
    }

    @Test
    void 복지시설_운영시간_null_과_시각을_해석한다() throws IOException {
        expectLogin(fakeJwt(inOneDay()));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_WELFARE))
                .andRespond(withSuccess(sample("facility_welfare_info.json"), MediaType.APPLICATION_JSON));

        List<WelfareItem> list = client.welfare();

        WelfareItem fitness = list.stream().filter(w -> w.facilityId() == 1L).findFirst().orElseThrow();
        assertThat(fitness.updateDtm()).isNotNull();
        assertThat(fitness.operatingHourList()).hasSize(7);
        assertThat(fitness.operatingHourList()).anySatisfy(h -> {
            assertThat(h.operateStatus()).isFalse();
            assertThat(h.startTime()).isNull();
        });
        assertThat(fitness.operatingHourList()).anyMatch(h -> LocalTime.of(6, 0).equals(h.startTime()));
    }

    @Test
    void 프로그램과_예약의_중첩_목록과_상시종료일을_해석한다() throws IOException {
        expectLogin(fakeJwt(inOneDay()));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_PROGRAMS))
                .andRespond(withSuccess(sample("facility_programs_info.json"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_RESERVATIONS))
                .andRespond(withSuccess(sample("facility_reservations_info.json"), MediaType.APPLICATION_JSON));

        List<ProgramGroupItem> programs = client.programs();
        List<ReservationGroupItem> resv = client.reservations();

        assertThat(programs.stream().mapToInt(p -> p.programList().size()).sum()).isEqualTo(177);
        assertThat(programs).flatMap(ProgramGroupItem::programList)
                .anyMatch(p -> p.programEndDtm().getYear() == 9999);
        List<ReservationItem> all = resv.stream().flatMap(r -> r.reservationList().stream()).toList();
        assertThat(all).hasSize(66);
        assertThat(all).filteredOn(r -> "CANCL".equals(r.reservationStatusCode()))
                .allSatisfy(r -> assertThat(r.canceledDtm()).isNotNull());
    }

    @Test
    void 구조_미정_API_는_원문과_건수를_돌려준다() throws IOException {
        expectLogin(fakeJwt(inOneDay()));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_ROOM_USAGE))
                .andRespond(withSuccess(sample("rooms_usage.json"), MediaType.APPLICATION_JSON));

        RawPage page = client.raw(PartnerApiClient.PATH_ROOM_USAGE);

        assertThat(page.totalCount()).isZero();
        assertThat(page.body()).contains("\"IF000\"");
    }

    @Test
    void 응답_401_이면_토큰을_재발급하고_한_번_재시도한다() throws IOException {
        String first = fakeJwt(inOneDay());
        String second = fakeJwt(inOneDay() + 60);
        expectLogin(first);
        server.expect(requestTo(BASE + PartnerApiClient.PATH_FLOORS))
                .andExpect(header("Authorization", "Bearer " + first))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"IF243\",\"data\":null,\"message\":\"인증정보가 올바르지 않거나 만료되었습니다.\"}"));
        expectLogin(second);
        server.expect(requestTo(BASE + PartnerApiClient.PATH_FLOORS))
                .andExpect(header("Authorization", "Bearer " + second))
                .andRespond(withSuccess(sample("floors.json"), MediaType.APPLICATION_JSON));

        assertThat(client.floors()).hasSize(22);
        server.verify();
    }

    @Test
    void JSON_이_아닌_오류_응답도_PartnerException_으로_바뀐다() {
        expectLogin(fakeJwt(inOneDay()));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_SEATS))
                .andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT).contentType(MediaType.TEXT_HTML)
                        .body("<!DOCTYPE html><html><body><h1>An error occurred.</h1></body></html>"));

        assertThatThrownBy(() -> client.seats())
                .isInstanceOf(PartnerException.class)
                .hasMessageContaining("HTTP 504")
                .hasMessageContaining("JSON 아닌 응답")
                .satisfies(e -> assertThat(((PartnerException) e).getHttpStatus()).isEqualTo(504));
    }

    @Test
    void 정상코드가_아니면_PartnerException() {
        expectLogin(fakeJwt(inOneDay()));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_ROOMS))
                .andRespond(withSuccess("{\"code\":\"IF999\",\"message\":\"점검 중\",\"data\":null}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.rooms())
                .isInstanceOf(PartnerException.class)
                .hasMessageContaining("IF999");
    }

    @Test
    void 로그인_실패는_PARTNER_AUTH_FAILED() {
        server.expect(requestTo(BASE + "/api/v1/login/external"))
                .andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT).contentType(MediaType.TEXT_HTML).body("<html>nginx</html>"));

        assertThatThrownBy(() -> client.floors())
                .isInstanceOf(PartnerException.class)
                .satisfies(e -> assertThat(((PartnerException) e).getErrorCode()).isEqualTo(PartnerErrorCode.PARTNER_AUTH_FAILED));
    }

    @Test
    void 토큰_만료시각은_JWT_exp_에서_읽는다() {
        long exp = inOneDay();
        expectLogin(fakeJwt(exp));
        server.expect(requestTo(BASE + PartnerApiClient.PATH_FLOORS))
                .andRespond(withSuccess("{\"code\":\"IF000\",\"data\":{\"items\":[],\"totalCount\":0}}", MediaType.APPLICATION_JSON));

        client.floors();

        assertThat(tokens.expiresAt().getEpochSecond()).isEqualTo(exp);
    }
}
