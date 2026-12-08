package com.mpole.hana.hqsbuilding.domain.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Schema(description = "시간대 1개 (기간 내 같은 시각의 평균). 막대/선에 무엇을 쓸지는 화면이 고른다")
public record HourlyUsage(
        @Schema(description = "시 (0~23, KST)", example = "12") int hour,
        @Schema(description = "사용률(%)", example = "80.5") BigDecimal usageRate,
        @Schema(description = "평균 사용 수", example = "223.4") BigDecimal inUseAvg,
        @Schema(description = "최대 사용 수", example = "241") Integer inUseMax,
        @Schema(description = "수집 완전도(%) — 100 미만이면 그 시간 일부 수집 누락", example = "100") Integer sampleCompleteness
) {
    public static List<HourlyUsage> empty24() {
        return fill24(Map.of());
    }

    /** 0~23시를 모두 채운다 (없는 시간은 값 null) */
    public static List<HourlyUsage> fill24(Map<Integer, HourlyUsage> byHour) {
        List<HourlyUsage> out = new ArrayList<>(24);
        for (int h = 0; h < 24; h++) {
            out.add(byHour.getOrDefault(h, new HourlyUsage(h, null, null, null, null)));
        }
        return out;
    }
}
