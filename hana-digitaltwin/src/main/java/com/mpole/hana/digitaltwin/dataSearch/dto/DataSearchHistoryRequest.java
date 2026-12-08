package com.mpole.hana.digitaltwin.dataSearch.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 데이터 검색 — 값 이력 조회 조건 (2026-11-30).
 *
 * <p><b>기간은 날짜(yyyy-MM-dd)로 받는다.</b> 서버가 KST 기준으로
 * {@code from} → 그 날 00:00:00, {@code to} → 그 날 23:59:59.999… (다음 날 00:00 미만)으로 바꿔 조회한다.
 * 기간은 필수 — {@code tbl_device_value_history} 는 1분 주기로 쌓이는 하이퍼테이블이라 기간 없이 풀스캔하면 안 된다.</p>
 *
 * <p>예시값은 개발 DB(.88) 실제 값 기준 — 공기조화기 AHU-B1-03/04, AHU-01-01 (기계제어, 이력 있음).
 * 요청 본문 예시는 클래스 {@code example} 로 준다 — 배열 필드에만 예시를 달면 Swagger UI 가 본문 예시를 만들 때
 * 항목 타입(int64)의 최댓값(9007199254740991)을 넣어버린다.</p>
 */
@Schema(
        description = "데이터 검색 값 이력 조회 조건 — 기간은 날짜(yyyy-MM-dd), 서버가 KST 하루 시작·끝으로 변환",
        example = """
                {
                  "deviceIds": [10161, 10162, 10163],
                  "from": "2026-11-01",
                  "to": "2026-11-02",
                  "page": 0,
                  "size": 50
                }
                """
)
public record DataSearchHistoryRequest(

        @ArraySchema(
                arraySchema = @Schema(description = "조회할 장비 ID (1~100개)", example = "[10161, 10162, 10163]",
                        requiredMode = Schema.RequiredMode.REQUIRED),
                schema = @Schema(type = "integer", format = "int64", example = "10161"),
                minItems = 1, maxItems = 100)
        @NotEmpty @Size(max = 100) List<Long> deviceIds,

        @Schema(description = "시작일(yyyy-MM-dd). 그 날 00:00:00(KST)부터 조회", example = "2026-11-01",
                type = "string", format = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull LocalDate from,

        @Schema(description = "종료일(yyyy-MM-dd). 그 날 23:59:59.999(KST)까지 조회", example = "2026-11-02",
                type = "string", format = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull LocalDate to,

        @Schema(description = "페이지(0부터). 생략 시 0", example = "0", nullable = true)
        Integer page,

        @Schema(description = "페이지 크기(펼친 태그 행 기준). 생략 시 50, 최대 500", example = "50", nullable = true)
        Integer size
) {
}
