package com.mpole.hana.hqsbuilding.global.config;

import com.mpole.hana.hqsbuilding.global.exception.ErrorCode;
import com.mpole.hana.hqsbuilding.global.exception.ErrorCodeRegistry;
import com.mpole.hana.hqsbuilding.global.filter.RequestIdFilter;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse.ErrorBody;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * API 문서(springdoc) 공통 설정. <b>문서 전용</b> — 실제 에러 응답은 GlobalExceptionHandler 가 만든다.
 *
 * <p>공통 에러 응답은 API 마다 붙이지 않고 <b>문서 상단 설명에 한 번만</b> 보여 준다
 * (응답 형식 · 예시 · 에러 코드 표). 에러 코드 표는 {@link ErrorCodeRegistry} 에서 만들므로
 * 새 ErrorCode enum 을 추가하면 문서에도 자동으로 나온다.
 *
 * <p>{@code ApiErrorResponse} schema 는 components 에 등록해 둔다 — 화면에는 안 보여도
 * 스펙(/v3/api-docs)을 쓰는 코드 생성 도구가 실패 응답 타입을 알 수 있게.
 * 응답 형식(ApiResponse · ErrorBody)을 바꾸면 이 파일의 설명 · 예시도 함께 고친다.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    static final String ERROR_SCHEMA = "ApiErrorResponse";

    /** 문서 전용: 실패 응답의 모양. 실제 응답은 ApiResponse&lt;Void&gt; 의 실패 형태와 같다. */
    @io.swagger.v3.oas.annotations.media.Schema(name = ERROR_SCHEMA, description = "실패 응답 (모든 4xx · 5xx 공통)")
    record ApiErrorResponseDoc(
            @io.swagger.v3.oas.annotations.media.Schema(example = "false") boolean success,
            ErrorBody error,
            @io.swagger.v3.oas.annotations.media.Schema(example = "a8916a1583ed4bc9",
                    description = "요청 추적 ID. 응답 헤더 X-Request-Id 와 같다") String requestId
    ) {
    }

    @Bean
    OpenApiCustomizer commonErrorDocumentation(ErrorCodeRegistry registry,
                                               @Value("${spring.application.name:API}") String appName) {
        return openApi -> {
            registerErrorSchema(openApi);
            Info info = openApi.getInfo() == null ? new Info() : openApi.getInfo();
            if (info.getTitle() == null || info.getTitle().startsWith("OpenAPI definition")) {
                info.setTitle(appName + " API");
            }
            info.setDescription(description(registry.all()));
            openApi.setInfo(info);
        };
    }

    // ── helpers ──

    /** ApiErrorResponse 와 안에 든 ErrorBody · FieldErrorDetail 까지 components 에 등록. */
    static void registerErrorSchema(OpenAPI openApi) {
        if (openApi.getComponents() == null) {
            openApi.setComponents(new Components());
        }
        Components components = openApi.getComponents();
        ModelConverters.getInstance().readAll(ApiErrorResponseDoc.class).forEach((name, schema) -> {
            if (components.getSchemas() == null || !components.getSchemas().containsKey(name)) {
                components.addSchemas(name, schema);
            }
        });
    }

    /**
     * 문서 상단(Introduction)에 보일 Markdown. {@code ##} 제목은 Scalar 왼쪽 사이드바 메뉴가 된다.
     */
    static String description(List<ErrorCode> codes) {
        StringBuilder md = new StringBuilder();
        md.append("""
                ## 공통 응답 형식

                모든 API 는 같은 envelope 로 응답한다. 응답 헤더 `%s` 와 본문 `requestId` 는 같은 값 — 문의 · 로그 검색에 쓴다.

                **성공**
                ```json
                { "success": true, "data": { }, "requestId": "a8916a1583ed4bc9" }
                ```

                **실패** (모든 4xx · 5xx 공통, schema `%s`)
                ```json
                {
                  "success": false,
                  "error": {
                    "code": "VALIDATION_ERROR",
                    "no": 1001,
                    "message": "입력값이 올바르지 않습니다.",
                    "fields": [ { "field": "name", "reason": "공백일 수 없습니다" } ]
                  },
                  "requestId": "a8916a1583ed4bc9"
                }
                ```
                - `error.code` — 앱이 분기하는 값 (이름 불변) · `error.no` — 화면 표시 · 문의용 번호
                - `error.fields` — 입력 검증 실패일 때만
                - 5xx 의 `message` 는 일반 문구 — 상세는 `requestId` 로 서버 로그에서 확인
                - 코드 목록은 API 로도 받을 수 있다: `GET /api/v1/system/error-codes`

                ## 에러 코드

                서버에 정의된 에러 코드 %d개 (번호 순).

                """.formatted(RequestIdFilter.HEADER, ERROR_SCHEMA, codes.size()));

        // 그룹(enum)별로 소제목 + 4열 표. codes 가 번호순이라 그룹 순서 · 그룹 안 순서가 그대로 유지된다
        Map<String, List<ErrorCode>> byGroup = codes.stream()
                .collect(Collectors.groupingBy(c -> c.getClass().getSimpleName(), LinkedHashMap::new, Collectors.toList()));
        byGroup.forEach((group, list) -> {
            md.append("### ").append(group)
              .append(" (").append(list.getFirst().no()).append('~').append(list.getLast().no()).append(")\n\n")
              .append("| no | code | HTTP | 메시지 |\n")
              .append("|---|---|---|---|\n");
            for (ErrorCode c : list) {
                md.append("| ").append(c.no())
                  .append(" | `").append(c.code()).append('`')
                  .append(" | ").append(c.status().value())
                  .append(" | ").append(c.message().replace("|", "\\|"))
                  .append(" |\n");
            }
            md.append('\n');
        });
        return md.toString();
    }
}
