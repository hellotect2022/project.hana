package com.mpole.hana.digitaltwin.dataSearch.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 데이터 검색 — SOP 상황 버튼 1개 = SOP 템플릿 1개 (2026-11-30).
 * <p>활성이고 STEP 이 1개 이상 있는 템플릿만 내려준다(본문이 빈 TEST 템플릿 등 제외).</p>
 */
@Schema(description = "SOP 상황(템플릿) 선택지")
public record DataSearchSopTemplateResponse(
        @Schema(description = "템플릿 ID", example = "5") Long templateId,
        @Schema(description = "템플릿 코드", example = "POWER_OUTAGE") String templateCode,
        @Schema(description = "템플릿 이름(버튼 표시)", example = "정전/복전 SOP") String templateName,
        @Schema(description = "STEP 수", example = "7") int stepCount
) {
}
