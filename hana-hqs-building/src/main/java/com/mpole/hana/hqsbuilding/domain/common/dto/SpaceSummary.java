package com.mpole.hana.hqsbuilding.domain.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

@Schema(description = "운영 현황 (좌석·회의실·사물함 공통) — 화면 상단 '전체/사용/미사용 · 현재 사용률'")
public record SpaceSummary(
        @Schema(description = "전체 수 (화면 노출 대상)", example = "278") int total,
        @Schema(description = "사용 중 (좌석: 체크인)", example = "30") int inUse,
        @Schema(description = "예약·미입실 (좌석: 예약 후 미체크인). 해당 없으면 0", example = "15") int reserved,
        @Schema(description = "미사용 = total − inUse − reserved", example = "233") int vacant,
        @Schema(description = "현재 사용률(%) = inUse / total × 100, 소수 1자리", example = "10.8") BigDecimal usageRate,
        @Schema(description = "이용 데이터 제공 여부. false 면 inUse·reserved 는 0 고정 (회의실·사물함 — 오토에버 이용정보 구조 미확인)",
                example = "true") boolean usageDataAvailable,
        @Schema(description = "데이터 기준 시각 (마지막 이용 동기화 성공 시각)", example = "2026-12-02T15:45:00+09:00") OffsetDateTime asOf
) {
    public static SpaceSummary of(int total, int inUse, int reserved, boolean available, OffsetDateTime asOf) {
        return new SpaceSummary(total, inUse, reserved, Math.max(total - inUse - reserved, 0),
                rate(inUse, total), available, asOf);
    }

    public static BigDecimal rate(double part, double whole) {
        if (whole <= 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        return BigDecimal.valueOf(part * 100.0 / whole).setScale(1, RoundingMode.HALF_UP);
    }
}
