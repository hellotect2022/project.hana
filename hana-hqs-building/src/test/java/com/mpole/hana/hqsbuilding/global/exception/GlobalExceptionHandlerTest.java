package com.mpole.hana.hqsbuilding.global.exception;

import com.mpole.hana.hqsbuilding.global.filter.RequestIdFilter;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** DB 없이 컨트롤러 · 예외 처리기 · requestId 필터만 띄워 응답 형식을 확인한다. */
class GlobalExceptionHandlerTest {

    @RestController
    static class TestController {
        record CreateRequest(@NotBlank String name) {
        }

        @GetMapping("/ok")
        ApiResponse<String> ok() {
            return ApiResponse.ok("hello");
        }

        @GetMapping("/not-found")
        ApiResponse<Void> notFound() {
            throw new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "장비를 찾을 수 없습니다. id=7");
        }

        @PostMapping("/create")
        ApiResponse<Void> create(@Valid @RequestBody CreateRequest req) {
            return ApiResponse.ok();
        }

        @GetMapping("/boom")
        ApiResponse<Void> boom() {
            throw new IllegalStateException("내부 상세 메시지");
        }

        @GetMapping("/no-db")
        ApiResponse<Void> noDb() {
            throw new CannotGetJdbcConnectionException("db down");
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestIdFilter())
            .build();

    @Test
    void 성공_응답은_data_와_requestId() throws Exception {
        mvc.perform(get("/ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("hello"))
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(header().exists(RequestIdFilter.HEADER));
    }

    @Test
    void 들어온_X_Request_Id_를_그대로_쓴다() throws Exception {
        mvc.perform(get("/ok").header(RequestIdFilter.HEADER, "abc-123"))
                .andExpect(header().string(RequestIdFilter.HEADER, "abc-123"))
                .andExpect(jsonPath("$.requestId").value("abc-123"));
    }

    @Test
    void BusinessException_은_코드의_상태와_메시지() throws Exception {
        mvc.perform(get("/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.no").value(1201))
                .andExpect(jsonPath("$.error.message").value("장비를 찾을 수 없습니다. id=7"));
    }

    @Test
    void 검증_실패는_필드별_사유() throws Exception {
        mvc.perform(post("/create").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields[0].field").value("name"));
    }

    @Test
    void 깨진_JSON_은_MALFORMED_REQUEST() throws Exception {
        mvc.perform(post("/create").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void 알수없는_예외는_500_이고_내부_메시지를_숨긴다() throws Exception {
        mvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error.message").value(CommonErrorCode.INTERNAL_ERROR.message()));
    }

    @Test
    void DB_연결_실패는_503() throws Exception {
        mvc.perform(get("/no-db"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("DB_UNAVAILABLE"));
    }

    @Test
    void 지원하지_않는_메서드는_405() throws Exception {
        mvc.perform(post("/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }
}
