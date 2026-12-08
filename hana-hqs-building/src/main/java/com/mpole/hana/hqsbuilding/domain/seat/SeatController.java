package com.mpole.hana.hqsbuilding.domain.seat;

import com.mpole.hana.hqsbuilding.domain.common.RankOrder;
import com.mpole.hana.hqsbuilding.domain.common.dto.SpaceSummary;
import com.mpole.hana.hqsbuilding.domain.common.dto.UsageStats;
import com.mpole.hana.hqsbuilding.domain.seat.SeatDto.SeatItem;
import com.mpole.hana.hqsbuilding.domain.seat.SeatDto.SeatRankItem;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "01. 좌석", description = "좌석 탭 — 3D 상태 · 운영 현황 · 사용 통계/추이 · 예약 순위. 데이터는 5분마다 갱신")
@RestController
@RequestMapping("/api/v1/seats")
public class SeatController {

    private final SeatService service;

    public SeatController(SeatService service) {
        this.service = service;
    }

    @Operation(summary = "01.01 좌석 목록·현재 상태",
            description = "3D 색칠용. status IN_USE(체크인) · RESERVED(예약 후 미체크인) · VACANT. unityObjectKey 로 3D 객체를 찾는다.")
    @GetMapping
    public ApiResponse<List<SeatItem>> seats(
            @Parameter(description = "층 코드 (기본 ALL)", example = "11F") @RequestParam(defaultValue = "ALL") String floor) {
        return ApiResponse.ok(service.getSeats(floor));
    }

    @Operation(summary = "01.02 좌석 운영 현황", description = "전체 · 사용 · 예약 · 미사용 · 현재 사용률(사용/전체).")
    @GetMapping("/summary")
    public ApiResponse<SpaceSummary> summary(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor) {
        return ApiResponse.ok(service.getSummary(floor));
    }

    @Operation(summary = "01.03 좌석 사용 통계·추이",
            description = "기간 사용률(운영시간대 기준) · 평균 사용시간 · 총 사용 수 · 0~23시 추이. "
                    + "기간은 from~to (KST 날짜, 양끝 포함, 최대 366일). 화면의 금일·전일·최근 7일·30일 버튼은 클라이언트가 날짜로 바꿔 보낸다. "
                    + "dataFrom 이전 기간은 데이터가 없다 (오토에버 API 가 과거 조회를 제공하지 않아 이 서버가 쌓은 만큼만).")
    @GetMapping("/stats")
    public ApiResponse<UsageStats> stats(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "시작일 yyyy-MM-dd (포함)", example = "2026-11-26", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 yyyy-MM-dd (포함)", example = "2026-12-02", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(service.getStats(floor, from, to));
    }

    @Operation(summary = "01.04 좌석 예약 순위",
            description = "기간 내 이용(예약·배정) 건수 순위. TOP=인기 · BOTTOM=비인기(0건 포함). 좌석은 정원이 없어 규모 정보는 없다. "
                    + "기간은 from~to (KST 날짜, 양끝 포함, 최대 366일).")
    @GetMapping("/ranking")
    public ApiResponse<List<SeatRankItem>> ranking(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "시작일 yyyy-MM-dd (포함)", example = "2026-11-26", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 yyyy-MM-dd (포함)", example = "2026-12-02", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "TOP(인기) · BOTTOM(비인기)", example = "TOP") @RequestParam(defaultValue = "TOP") RankOrder order,
            @Parameter(description = "건수 1~50", example = "5") @RequestParam(defaultValue = "5") int limit) {
        return ApiResponse.ok(service.getRanking(floor, from, to, order, limit));
    }
}
