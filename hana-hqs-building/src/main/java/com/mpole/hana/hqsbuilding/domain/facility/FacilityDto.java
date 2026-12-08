package com.mpole.hana.hqsbuilding.domain.facility;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

/** 04. 복지시설 API 응답 모델. */
public final class FacilityDto {

    private FacilityDto() {
    }

    @Schema(description = "복지시설 1개 (3D 색칠·목록)")
    public record FacilityItem(
            @Schema(description = "시설 ID", example = "1") long facilityId,
            @Schema(description = "시설명", example = "피트니스센터") String name,
            @Schema(description = "층 코드", example = "B1F") String floorCode,
            @Schema(description = "층 표기", example = "B1F") String floorName,
            @Schema(description = "Unity 오브젝트 키 — 보완 데이터가 없으면 시설명", example = "피트니스센터") String unityObjectKey,
            @Schema(description = "정원 (보완 데이터, 미등록이면 null → 화면 '--')", example = "30") Integer capacity,
            @Schema(description = "지금 운영 중 여부 (오늘 운영시간 기준)", example = "true") boolean operating,
            @Schema(description = "오늘 운영 시작 (휴무면 null)", example = "06:00:00") LocalTime todayStart,
            @Schema(description = "오늘 운영 종료 (휴무면 null)", example = "21:00:00") LocalTime todayEnd,
            @Schema(description = "현재 이용 — 지금 진행 중인 비취소 예약 수 (예약 1건 = 1명 가정, 예약 없이 쓰는 시설은 반영 안 됨)",
                    example = "3") long currentCount
    ) {
    }

    @Schema(description = "복지시설 팝업 상세")
    public record FacilityDetail(
            @Schema(description = "시설 기본 정보·현재 상태") FacilityItem facility,
            @Schema(description = "상태 OPEN(운영 중) · CLOSED", example = "OPEN") String status,
            @Schema(description = "요일별 운영시간 (weekday 1=월 … 7=일)") List<OperatingHour> weekHours,
            @Schema(description = "오늘 예약 현황") TodayReservations todayReservations,
            @Schema(description = "지금 운영 기간인 프로그램 (최대 50)") List<ProgramItem> programs
    ) {
    }

    @Schema(description = "요일 1개 운영시간")
    public record OperatingHour(
            @Schema(description = "요일 1=월 … 7=일", example = "1") int weekday,
            @Schema(description = "운영 여부", example = "true") boolean operateStatus,
            @Schema(description = "시작 (휴무면 null)", example = "06:00:00") LocalTime startTime,
            @Schema(description = "종료 (휴무면 null)", example = "21:00:00") LocalTime endTime
    ) {
    }

    @Schema(description = "오늘 시작하는 예약 집계")
    public record TodayReservations(
            @Schema(description = "예약 (취소 제외)", example = "12") long reserved,
            @Schema(description = "취소", example = "3") long canceled,
            @Schema(description = "아직 시작 전인 예약", example = "5") long upcoming
    ) {
    }

    @Schema(description = "프로그램 1개")
    public record ProgramItem(
            @Schema(description = "프로그램 ID", example = "188") long programId,
            @Schema(description = "프로그램명", example = "[12월 1째주] 줌바 프로그램") String name,
            @Schema(description = "운영 시작", example = "2026-11-30T00:00:00+09:00") OffsetDateTime startAt,
            @Schema(description = "운영 종료 (9999-12-31 = 상시)", example = "2026-12-04T23:59:59+09:00") OffsetDateTime endAt,
            @Schema(description = "회차당 최대 인원", example = "12") Integer maxPersons
    ) {
    }

    @Schema(description = "복지시설 운영 현황 — 시설은 좌석 단위가 아니라 '운영 중 / 운영 종료 시설 수' 로 본다")
    public record FacilitySummary(
            @Schema(description = "전체 시설 수", example = "6") int total,
            @Schema(description = "지금 운영 중", example = "4") int operating,
            @Schema(description = "운영 종료·휴무", example = "2") int closed,
            @Schema(description = "운영률(%) = operating / total", example = "66.7") BigDecimal operatingRate,
            @Schema(description = "현재 이용 합계 (진행 중 예약 수)", example = "7") long currentCount
    ) {
    }

    @Schema(description = "복지시설 기간 통계 — 사용률 파이 · 평균 이용시간 · 총 이용 수 · 이용 추이")
    public record FacilityStats(
            @Schema(description = "조회 시작일", example = "2026-11-26") LocalDate from,
            @Schema(description = "조회 종료일", example = "2026-12-02") LocalDate to,
            @Schema(description = "시설별 이용 비중 (파이 차트)") List<FacilityShare> shares,
            @Schema(description = "평균 이용시간(분) — 예약 시작~종료", example = "50.0") BigDecimal avgUsageMinutes,
            @Schema(description = "총 이용 수 (취소 제외 예약)", example = "66") long totalUsageCount,
            @Schema(description = "0~23시 일평균 이용(진행 중 예약) 수") List<FacilityHourly> hourly,
            @Schema(description = "예약 데이터를 쌓기 시작한 날 (이전 기간은 비어 있음)", example = "2026-12-02") LocalDate dataFrom
    ) {
    }

    @Schema(description = "시설 1개 비중")
    public record FacilityShare(
            @Schema(description = "시설 ID", example = "3") long facilityId,
            @Schema(description = "시설명", example = "리차지존_주간") String name,
            @Schema(description = "이용 수 (취소 제외 예약)", example = "29") long count,
            @Schema(description = "비중(%)", example = "43.9") BigDecimal ratio
    ) {
    }

    @Schema(description = "시간대 1개")
    public record FacilityHourly(
            @Schema(description = "시 (0~23, KST)", example = "12") int hour,
            @Schema(description = "일평균 이용(진행 중 예약) 수", example = "4.5") BigDecimal activeAvg
    ) {
    }

    @Schema(description = "시설별 예약/취소 (예약현황 막대)")
    public record ReservationStatus(
            @Schema(description = "시설 ID", example = "3") long facilityId,
            @Schema(description = "시설명", example = "리차지존_주간") String name,
            @Schema(description = "예약 (취소 제외)", example = "29") long reserved,
            @Schema(description = "취소", example = "8") long canceled
    ) {
    }

    // ── SQL 행 ──
    public record ByFacilityRow(long facilityId, String name, long reserved, long canceled, BigDecimal avgMinutes) {
    }

    public record HourlyRow(int hour, long activeCount) {
    }
}
