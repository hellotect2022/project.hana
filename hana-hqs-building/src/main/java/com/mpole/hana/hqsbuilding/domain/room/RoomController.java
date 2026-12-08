package com.mpole.hana.hqsbuilding.domain.room;

import com.mpole.hana.hqsbuilding.domain.common.*;
import com.mpole.hana.hqsbuilding.domain.common.dto.SpaceSummary;
import com.mpole.hana.hqsbuilding.domain.common.dto.UsageStats;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 02. 회의실. 기준정보(목록·정원)는 제공, 이용 관련 값은 오토에버 회의실 이용정보 구조가 확인될 때까지
 * usageDataAvailable=false 로 비워 둔다 (Gap R1). 응답 형식은 고정.
 */
@Tag(name = "02. 회의실", description = "회의실 탭 — 3D · 운영 현황 · 사용 통계 · 예약 순위. "
        + "※ 이용 데이터 미제공(usageDataAvailable=false) — 오토에버 이용정보 확보 후 값이 채워진다")
@RestController
@RequestMapping("/api/v1/rooms")
public class RoomController {

    @Schema(description = "회의실 1개")
    public record RoomItem(
            @Schema(description = "회의실 ID", example = "104") long roomId,
            @Schema(description = "회의실명", example = "11N-01") String roomName,
            @Schema(description = "유형 코드 NORML·EXECU·SPECL·ETC", example = "NORML") String typeCode,
            @Schema(description = "유형 표시명", example = "NORML") String typeName,
            @Schema(description = "정원 (보완 데이터 우선, 원본 0 은 null)", example = "8") Integer capacity,
            @Schema(description = "층 코드", example = "11F") String floorCode,
            @Schema(description = "층 표기", example = "11F") String floorName,
            @Schema(description = "구역 (보완 데이터)", example = "A구역") String zoneName,
            @Schema(description = "용도 (보완 데이터)", example = "세미나실") String usageName,
            @Schema(description = "Unity 오브젝트 키 — 보완 데이터가 없으면 회의실명", example = "11N-01") String unityObjectKey,
            @Schema(description = "상태 — 현재 UNKNOWN (이용정보 미제공). 확보 후 IN_USE·RESERVED·VACANT", example = "UNKNOWN") String status
    ) {
    }

    @Schema(description = "회의실 예약 순위 1건 — 이용정보 확보 전까지 빈 목록")
    public record RoomRankItem(
            @Schema(description = "순위", example = "1") int rank,
            @Schema(description = "회의실 ID", example = "104") long roomId,
            @Schema(description = "회의실명", example = "3F-세미나실") String roomName,
            @Schema(description = "예약 수", example = "157") long reservationCount,
            @Schema(description = "정원 (규모)", example = "20") Integer capacity,
            @Schema(description = "위치", example = "3F 본관 세미나실") String location
    ) {
    }

    private final JdbcClient jdbc;
    private final FloorResolver floors;
    private final PeriodResolver periods;
    private final String selectRooms;

    public RoomController(JdbcClient jdbc, SqlLoader sql, FloorResolver floors, PeriodResolver periods) {
        this.jdbc = jdbc;
        this.floors = floors;
        this.periods = periods;
        this.selectRooms = sql.get("room/select-rooms");
    }

    @Operation(summary = "02.01 회의실 목록", description = "3D 표시용 목록 · 정원. status 는 이용정보 확보 전까지 UNKNOWN")
    @GetMapping
    public ApiResponse<List<RoomItem>> rooms(
            @Parameter(description = "층 코드 (기본 ALL)", example = "11F") @RequestParam(defaultValue = "ALL") String floor) {
        return ApiResponse.ok(findRooms(floor));
    }

    @Operation(summary = "02.02 회의실 운영 현황", description = "전체 수만 제공. 사용·미사용·사용률은 이용정보 확보 전까지 0 (usageDataAvailable=false)")
    @GetMapping("/summary")
    public ApiResponse<SpaceSummary> summary(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor) {
        int total = findRooms(floor).size();
        return ApiResponse.ok(new SpaceSummary(total, 0, 0, total, SpaceSummary.rate(0, 0), false, null));
    }

    @Operation(summary = "02.03 회의실 사용 통계·추이", description = "응답 형식만 고정 — 이용정보 확보 전까지 값 없음. 기간 from~to (양끝 포함, 최대 366일)")
    @GetMapping("/stats")
    public ApiResponse<UsageStats> stats(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "시작일 yyyy-MM-dd (포함)", example = "2026-11-26", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 yyyy-MM-dd (포함)", example = "2026-12-02", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        floors.resolve(floor);
        DateRange r = periods.resolve(from, to);
        return ApiResponse.ok(UsageStats.unavailable(r.from(), r.to()));
    }

    @Operation(summary = "02.04 회의실 예약 순위", description = "응답 형식만 고정 — 이용정보 확보 전까지 빈 목록. 기간 from~to")
    @GetMapping("/ranking")
    public ApiResponse<List<RoomRankItem>> ranking(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "시작일 yyyy-MM-dd (포함)", example = "2026-11-26", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 yyyy-MM-dd (포함)", example = "2026-12-02", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "TOP(인기) · BOTTOM(비인기)", example = "TOP") @RequestParam(defaultValue = "TOP") RankOrder order,
            @Parameter(description = "건수", example = "5") @RequestParam(defaultValue = "5") int limit) {
        floors.resolve(floor);
        periods.resolve(from, to);
        return ApiResponse.ok(List.of());
    }

    private List<RoomItem> findRooms(String floor) {
        FloorScope scope = floors.resolve(floor);
        if (scope.isEmpty()) {
            return List.of();
        }
        return jdbc.sql(selectRooms).param("floorIds", scope.partnerFloorIds()).query(RoomItem.class).list();
    }
}
