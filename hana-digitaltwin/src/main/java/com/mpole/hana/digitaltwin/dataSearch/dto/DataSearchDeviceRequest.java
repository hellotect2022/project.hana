package com.mpole.hana.digitaltwin.dataSearch.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 데이터 검색 — 장비 목록 조회 조건 (GET 쿼리 파라미터, 2026-11-30).
 * <p>컨트롤러에서 {@code @ParameterObject} 로 받는다. 예시값은 개발 DB(.88) 실제 값 기준.</p>
 */
@Schema(description = "데이터 검색 장비 목록 조회 조건")
public record DataSearchDeviceRequest(

        @ArraySchema(
                arraySchema = @Schema(
                        description = "관제분류(tbl_device_system) ID, 1개 이상. 쿼리로는 `systemIds=1&systemIds=7` 또는 `systemIds=1,7,12`",
                        example = "[1, 7, 12]",
                        requiredMode = Schema.RequiredMode.REQUIRED),
                schema = @Schema(type = "integer", format = "int64"),
                minItems = 1)
        List<Long> systemIds,

        @Schema(description = "층(tbl_unity_loc_floor) ID. 생략하면 전체 층(층 없는 장비 포함)", example = "18", nullable = true)
        Long floorId,

        @Schema(description = "장비명·표시명 부분일치 검색어(대소문자 무시)", example = "AHU", nullable = true)
        String keyword,

        @Schema(description = "페이지(0부터). 생략 시 0", example = "0", nullable = true)
        Integer page,

        @Schema(description = "페이지 크기. 생략 시 200, 최대 1000", example = "200", nullable = true)
        Integer size
) {
}
