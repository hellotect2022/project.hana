package com.mpole.hana.hqsbuilding.domain.system.controller;

import com.mpole.hana.hqsbuilding.domain.system.service.SystemService;
import com.mpole.hana.hqsbuilding.global.exception.ErrorCodeRegistry;
import com.mpole.hana.hqsbuilding.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** error-codes API — DB 없이 확인 (Repository 는 쓰지 않으므로 null). */
class SystemControllerTest {

    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new SystemController(new SystemService(null, new ErrorCodeRegistry())))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void 에러_코드_목록을_번호순으로_돌려준다() throws Exception {
        mvc.perform(get("/api/v1/system/error-codes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.data[0].no").value(1000))
                .andExpect(jsonPath("$.data[0].status").value(400))
                .andExpect(jsonPath("$.data[0].group").value("CommonErrorCode"));
    }

    @Test
    void group_으로_거를_수_있다() throws Exception {
        mvc.perform(get("/api/v1/system/error-codes").param("group", "NoSuchGroup"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }
}
