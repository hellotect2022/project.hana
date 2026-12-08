package com.mpole.hana.hqsbuilding.partner;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;

/**
 * Partner API 저수준 송수신. 상태 코드와 본문 문자열을 그대로 돌려준다(예외로 바꾸지 않음).
 *
 * <p>본문을 문자열로 받는 이유: 실측상 오류 응답이 JSON 이 아닐 수 있다
 * (로그인 비밀값 오류 → nginx 504 HTML). 해석은 호출 쪽에서 한다.
 * <p>POST 는 본문이 없으면 400 이므로 조회 API 에는 항상 {@code {}} 이상을 보낸다.
 */
@Component
public class PartnerHttp {

    private final RestClient client;

    public PartnerHttp(RestClient partnerRestClient) {
        this.client = partnerRestClient;
    }

    public record Raw(int status, String body) {
        public boolean ok() {
            return status == 200;
        }
    }

    /**
     * @param method   GET / POST
     * @param path     base-url 뒤 경로 (예 {@code /inbound/device/api/v1/hqs/seats})
     * @param jsonBody POST 본문 (GET 이면 null)
     * @param token    Bearer 토큰 (로그인이면 null)
     */
    public Raw exchange(HttpMethod method, String path, String jsonBody, String token) {
        try {
            RestClient.RequestBodySpec spec = client.method(method).uri(path)
                    .accept(MediaType.APPLICATION_JSON);
            if (token != null) {
                spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            }
            if (jsonBody != null) {
                spec.contentType(MediaType.APPLICATION_JSON).body(jsonBody);
            }
            return spec.exchange((request, response) ->
                    new Raw(response.getStatusCode().value(),
                            new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8)));
        } catch (RestClientException e) {
            throw new PartnerException(PartnerErrorCode.PARTNER_UNREACHABLE,
                    "Partner 연결 실패 " + method + " " + path + " : " + e.getMessage(), e);
        }
    }
}
