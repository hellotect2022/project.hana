package com.mpole.hana.hqsbuilding.global.config;

import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.global.exception.ErrorCode;
import com.mpole.hana.hqsbuilding.global.exception.ErrorCodeRegistry;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

    private final OpenAPI openApi = new OpenAPI().info(new Info().title("OpenAPI definition").version("v0"));

    private void customize() {
        new OpenApiConfig().commonErrorDocumentation(new ErrorCodeRegistry(), "sample_api").customise(openApi);
    }

    /**
     * 두 번째 그룹 흉내. enum 이 아니라 record — enum 이면 ErrorCodeRegistry 스캔에 잡혀 다른 테스트에 섞인다.
     */
    record DeviceErrorCode(String code, int no) implements ErrorCode {
        public HttpStatus status() { return HttpStatus.NOT_FOUND; }
        public String message() { return "장비를 찾을 수 없습니다."; }
    }

    @Test
    void 문서_상단에_응답_형식과_에러_코드_표를_한번만_넣는다() {
        customize();
        String md = openApi.getInfo().getDescription();
        assertThat(md).contains("## 공통 응답 형식", "\"success\": false", "## 에러 코드", "GET /api/v1/system/error-codes");
        for (CommonErrorCode c : CommonErrorCode.values()) {
            assertThat(md).contains("| " + c.no() + " | `" + c.code() + "` | " + c.status().value() + " |");
        }
    }

    @Test
    void 에러_코드는_그룹별_소제목과_4열_표로_나뉜다() {
        List<ErrorCode> codes = new ArrayList<>(List.of(CommonErrorCode.values()));
        codes.add(new DeviceErrorCode("DEVICE_NOT_FOUND", 2001));
        codes.add(new DeviceErrorCode("DEVICE_OFFLINE", 2002));

        String md = OpenApiConfig.description(codes);

        assertThat(md).contains("### CommonErrorCode (1000~1902)", "### DeviceErrorCode (2001~2002)",
                "| no | code | HTTP | 메시지 |", "| 2001 | `DEVICE_NOT_FOUND` | 404 | 장비를 찾을 수 없습니다. |");
        assertThat(md.indexOf("### CommonErrorCode")).isLessThan(md.indexOf("### DeviceErrorCode"));
        assertThat(md).doesNotContain("| 그룹 |");
    }

    @Test
    void 기본_제목이면_앱_이름으로_바꾼다() {
        customize();
        assertThat(openApi.getInfo().getTitle()).isEqualTo("sample_api API");
    }

    @Test
    void ApiErrorResponse_schema_를_등록한다() {
        customize();
        assertThat(openApi.getComponents().getSchemas()).containsKeys("ApiErrorResponse", "ErrorBody", "FieldErrorDetail");
    }
}
