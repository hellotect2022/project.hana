package com.mpole.hana.hqsbuilding.global.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * springdoc(2.8.x) + Scalar 가 Spring Boot 3.4 에서 실제로 동작하는지 — 문서는 Unity 담당자 인계 수단이라 깨지면 안 된다.
 * local 프로필(기본)에서 api-docs·scalar 가 켜져 있다. DB 접속 없이 동작.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiDocsEndpointTest {

    @Autowired
    MockMvc mvc;

    @Test
    void OpenAPI_스펙에_관리_API_와_에러코드_표가_나온다() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/v1/admin/sync/{job}")))
                .andExpect(content().string(containsString("99.11")))
                .andExpect(content().string(containsString("/api/v1/seats/stats")))
                .andExpect(content().string(containsString("/api/v1/facilities/{facilityId}")))
                .andExpect(content().string(containsString("PARTNER_UNREACHABLE")));
    }

    @Test
    void Scalar_화면이_열리고_태그와_API_가_글자순으로_정렬된다() throws Exception {
        // springdoc 2.8.13·14(scalar 0.1.x)는 정렬 설정을 무시했다 → 2.8.15+ 에서 설정이 화면 구성에 실려야 한다
        mvc.perform(get("/scalar"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"tagsSorter\":\"alpha\"")))
                .andExpect(content().string(containsString("\"operationsSorter\":\"alpha\"")));
    }

    @Test
    void 관리_API_는_키가_없으면_거부된다() throws Exception {
        mvc.perform(get("/api/v1/admin/sync-logs"))
                .andExpect(status().is4xxClientError());
    }
}
