package com.mpole.hana.hqsbuilding.domain.facility;

import com.mpole.hana.hqsbuilding.domain.facility.FacilityDto.*;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "04. 복지시설", description = "복지시설 탭 — 3D·팝업 · 운영 현황 · 사용 통계/추이 · 예약현황. 예약 데이터는 10분마다 갱신")
@RestController
@RequestMapping("/api/v1/facilities")
public class FacilityController {

    private final FacilityService service;

    public FacilityController(FacilityService service) {
        this.service = service;
    }

    @Operation(summary = "04.01 복지시설 목록·현재 상태",
            description = "operating = 오늘 운영시간 안인지. currentCount = 지금 진행 중인 예약 수 (예약 없이 쓰는 시설은 0).")
    @GetMapping
    public ApiResponse<List<FacilityItem>> facilities(
            @Parameter(description = "층 코드 (기본 ALL)", example = "B1F") @RequestParam(defaultValue = "ALL") String floor) {
        return ApiResponse.ok(service.getFacilities(floor));
    }

    @Operation(summary = "04.02 복지시설 상세(팝업)",
            description = "시설명 · 정원/현재 · 상태 · 예약현황(오늘) · 운영시간(요일별) · 진행 중 프로그램. 정원은 보완 데이터로 등록해야 나온다.")
    @GetMapping("/{facilityId}")
    public ApiResponse<FacilityDetail> facility(
            @Parameter(description = "시설 ID", example = "1") @PathVariable long facilityId) {
        return ApiResponse.ok(service.getFacility(facilityId));
    }

    @Operation(summary = "04.03 복지시설 운영 현황", description = "전체 · 운영 중 · 운영 종료 시설 수 · 운영률 · 현재 이용 합계")
    @GetMapping("/summary")
    public ApiResponse<FacilitySummary> summary(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor) {
        return ApiResponse.ok(service.getSummary(floor));
    }

    @Operation(summary = "04.04 복지시설 사용 통계·추이",
            description = "시설별 비중(파이) · 평균 이용시간 · 총 이용 수 · 0~23시 일평균 이용. 기간은 예약 시작일 기준 from~to (양끝 포함, 최대 366일).")
    @GetMapping("/stats")
    public ApiResponse<FacilityStats> stats(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "시작일 yyyy-MM-dd (포함)", example = "2026-11-26", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 yyyy-MM-dd (포함)", example = "2026-12-02", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(service.getStats(floor, from, to));
    }

    @Operation(summary = "04.05 복지시설 예약현황", description = "시설별 예약(취소 제외) / 취소 건수 — 예약현황 막대 차트. 기간은 예약 시작일 기준 from~to")
    @GetMapping("/reservation-status")
    public ApiResponse<List<ReservationStatus>> reservationStatus(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "시작일 yyyy-MM-dd (포함)", example = "2026-11-26", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 yyyy-MM-dd (포함)", example = "2026-12-02", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(service.getReservationStatus(floor, from, to));
    }
}
