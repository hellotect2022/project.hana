package com.mpole.hana.digitaltwin.dataSearch.dto;

/**
 * 데이터 검색 — 장비 목록 1행 (2026-11-30).
 * <p>화면이 쓰는 필드만 담는다. 층은 배치(존)가 없으면 null(화면 표시 "-").</p>
 */
public record DataSearchDeviceResponse(
        Long deviceId,
        String deviceName,
        String deviceDisplayName,
        Long categoryId,
        String categoryName,
        Long floorId,
        String floorName
) {
}
