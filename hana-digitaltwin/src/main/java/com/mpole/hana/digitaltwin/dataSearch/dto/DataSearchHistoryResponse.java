package com.mpole.hana.digitaltwin.dataSearch.dto;

import java.time.OffsetDateTime;

/**
 * 데이터 검색 — 값 이력 1행 = 스냅샷 1건의 태그 1개 (2026-11-30).
 * <p>이력은 장비 단위 JSONB 스냅샷({@code points[]})이라, 태그별로 행을 펼쳐 내려준다.</p>
 *
 * @param createdAt        이력 저장 시각(표의 "일시")
 * @param categoryName     장비 카테고리명(표의 "장비타입")
 * @param floorName        층 이름(표의 "위치", 배치 없으면 null)
 * @param triggerType      저장 이유 PERIODIC / CHANGE / EVENT
 * @param valueUpdatedAt   그 태그 값의 원본 시각(points[].updateDatetime 원문 문자열)
 */
public record DataSearchHistoryResponse(
        OffsetDateTime createdAt,
        Long deviceId,
        String deviceName,
        String deviceDisplayName,
        String categoryName,
        String floorName,
        String triggerType,
        String tagName,
        String pointDisplayName,
        String valueRaw,
        String unit,
        String valueUpdatedAt
) {
}
