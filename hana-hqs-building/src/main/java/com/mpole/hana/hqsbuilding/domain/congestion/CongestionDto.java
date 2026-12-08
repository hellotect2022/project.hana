package com.mpole.hana.hqsbuilding.domain.congestion;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class CongestionDto {

    private CongestionDto() {
    }

    @Schema(description = "CCTV 혼잡도 측정 지점 1개 + 최신 측정값")
    public record CongestionItem(
            @Schema(description = "측정 지점 ID", example = "1") long postId,
            @Schema(description = "측정 지점명", example = "연결통로 남쪽") String postName,
            @Schema(description = "층 코드", example = "B3F") String floorCode,
            @Schema(description = "층 표기", example = "B3F") String floorName,
            @Schema(description = "주차장 구역 여부", example = "true") boolean parkYn,
            @Schema(description = "Unity 오브젝트 키 — 보완 데이터가 없으면 지점명", example = "연결통로 남쪽") String unityObjectKey,
            @Schema(description = "감지 인원 수", example = "2") Integer objectCount,
            @Schema(description = "점유율(%)", example = "2.5") BigDecimal shareRate,
            @Schema(description = "혼잡 상태명 (오토에버 값 그대로, 실측 '여유')", example = "여유") String statusName,
            @Schema(description = "측정 시각", example = "2026-12-02T15:46:00+09:00") OffsetDateTime measuredAt
    ) {
    }

    @Schema(description = "혼잡도 측정 1건")
    public record CongestionPoint(
            @Schema(description = "측정 시각", example = "2026-12-02T15:46:00+09:00") OffsetDateTime measuredAt,
            @Schema(description = "감지 인원 수", example = "2") Integer objectCount,
            @Schema(description = "점유율(%)", example = "2.5") BigDecimal shareRate,
            @Schema(description = "혼잡 상태명", example = "여유") String statusName
    ) {
    }
}
