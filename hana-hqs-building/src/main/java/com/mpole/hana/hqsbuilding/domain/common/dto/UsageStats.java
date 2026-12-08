package com.mpole.hana.hqsbuilding.domain.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "기간 사용 통계 (좌석·회의실·사물함 공통) — 사용률 도넛 · 평균 사용시간 · 총 사용 수 · 사용 추이 차트")
public record UsageStats(
        @Schema(description = "조회 시작일 (포함)", example = "2026-11-26") LocalDate from,
        @Schema(description = "조회 종료일 (포함)", example = "2026-12-02") LocalDate to,
        @Schema(description = "기간 사용률(%) — 운영시간대(기본 08~19시) 평균 사용 수 / 평균 전체 수. 데이터 없으면 null",
                example = "68.0") BigDecimal usageRate,
        @Schema(description = "평균 사용시간(분) — 체크인 관측 기준 근사값(오차 ± 수집 주기 5분). 데이터 없으면 null",
                example = "192.0") BigDecimal avgUsageMinutes,
        @Schema(description = "총 사용 수 — 기간 중 체크인된 이용 건수", example = "512") int totalUsageCount,
        @Schema(description = "시간대별 추이 0~23시 (24개, 데이터 없는 시간은 값 null)") List<HourlyUsage> hourly,
        @Schema(description = "이 서버가 이용 데이터를 쌓기 시작한 날. 이전 기간은 원천적으로 비어 있다 (오토에버 API 가 과거 조회를 제공하지 않음)",
                example = "2026-12-02") LocalDate dataFrom,
        @Schema(description = "이용 데이터 제공 여부. false 면 모든 값이 비어 있다 (회의실·사물함)", example = "true") boolean usageDataAvailable,
        @Schema(description = "데이터 기준 시각", example = "2026-12-02T15:45:00+09:00") OffsetDateTime asOf
) {
    public static UsageStats unavailable(LocalDate from, LocalDate to) {
        return new UsageStats(from, to, null, null, 0, HourlyUsage.empty24(), null, false, null);
    }
}
