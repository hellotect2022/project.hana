package com.mpole.hana.hqsbuilding.domain.seat;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** 01. 좌석 API 응답 모델. */
public final class SeatDto {

    private SeatDto() {
    }

    @Schema(description = "좌석 1개 + 현재 상태 (3D 색칠용)")
    public record SeatItem(
            @Schema(description = "좌석 ID", example = "2463") long seatId,
            @Schema(description = "좌석명", example = "11S-070") String seatName,
            @Schema(description = "좌석 유형 코드", example = "BENCH") String typeCode,
            @Schema(description = "좌석 유형 표시명 (코드표, 의미 미확인이면 코드 그대로)", example = "BENCH") String typeName,
            @Schema(description = "층 코드", example = "11F") String floorCode,
            @Schema(description = "층 표기", example = "11F") String floorName,
            @Schema(description = "구역 (보완 데이터)", example = "A구역") String zoneName,
            @Schema(description = "용도 (보완 데이터)", example = "업무공간") String usageName,
            @Schema(description = "Unity 오브젝트 키 — 보완 데이터가 없으면 좌석명", example = "11S-070") String unityObjectKey,
            @Schema(description = "상태 IN_USE(체크인) · RESERVED(예약·미체크인) · VACANT(미사용)", example = "IN_USE") String status,
            @Schema(description = "현재 이용 부서 (미사용이면 null)", example = "준법지원부") String departmentName
    ) {
    }

    /** 집계 행 */
    public record SummaryRow(int total, int inUse, int reserved) {
    }

    /** 세션 집계 행 */
    public record SessionRow(int usageCount, BigDecimal avgMinutes) {
    }

    @Schema(description = "좌석 이용 순위 1건")
    public record SeatRankItem(
            @Schema(description = "순위 (1부터)", example = "1") int rank,
            @Schema(description = "좌석 ID", example = "2463") long seatId,
            @Schema(description = "좌석명", example = "11S-070") String seatName,
            @Schema(description = "기간 내 이용(예약·배정) 건수", example = "12") long reservationCount,
            @Schema(description = "층 코드", example = "11F") String floorCode,
            @Schema(description = "위치 표시 — 층 표기 + 동·구역·용도(보완 데이터가 있을 때)", example = "11F A구역") String location
    ) {
    }

    /** 순위 행 */
    public record RankRow(long seatId, String seatName, String floorCode, String floorName, String zoneName,
                          String usageName, String buildingName, long reservationCount) {
    }
}
