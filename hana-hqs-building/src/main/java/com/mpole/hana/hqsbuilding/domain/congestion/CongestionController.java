package com.mpole.hana.hqsbuilding.domain.congestion;

import com.mpole.hana.hqsbuilding.domain.common.FloorResolver;
import com.mpole.hana.hqsbuilding.domain.common.FloorScope;
import com.mpole.hana.hqsbuilding.domain.congestion.CongestionDto.CongestionItem;
import com.mpole.hana.hqsbuilding.domain.congestion.CongestionDto.CongestionPoint;
import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 05. CCTV 혼잡도 — 조회 2개뿐이라 controller 가 repository 역할까지 한다 (화면 미정, Gap G1).
 */
@Tag(name = "05. 혼잡도", description = "CCTV 혼잡도 — 측정 지점별 최신값 · 이력. 1분마다 갱신. 시안에 화면은 없음(기획 확인 필요)")
@RestController
@RequestMapping("/api/v1/congestion")
public class CongestionController {

    static final int MAX_DAYS = 7;

    private final JdbcClient jdbc;
    private final FloorResolver floors;
    private final SyncClock clock;
    private final String selectCurrent;
    private final String selectHistory;

    public CongestionController(JdbcClient jdbc, SqlLoader sql, FloorResolver floors, SyncClock clock) {
        this.jdbc = jdbc;
        this.floors = floors;
        this.clock = clock;
        this.selectCurrent = sql.get("congestion/select-current");
        this.selectHistory = sql.get("congestion/select-history");
    }

    @Operation(summary = "05.01 혼잡도 현재값", description = "측정 지점별 최신 측정값")
    @GetMapping
    public ApiResponse<List<CongestionItem>> current(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor) {
        FloorScope scope = floors.resolve(floor);
        if (scope.isEmpty()) {
            return ApiResponse.ok(List.of());
        }
        return ApiResponse.ok(jdbc.sql(selectCurrent).param("floorIds", scope.partnerFloorIds())
                .query(CongestionItem.class).list());
    }

    @Operation(summary = "05.02 혼잡도 이력", description = "측정 지점 1개의 기간 이력 (from~to 양끝 포함, 최대 7일, 기본 오늘)")
    @GetMapping("/{postId}/history")
    public ApiResponse<List<CongestionPoint>> history(
            @Parameter(description = "측정 지점 ID", example = "1") @PathVariable long postId,
            @Parameter(description = "시작일 (기본 오늘)", example = "2026-12-02") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 (기본 시작일)", example = "2026-12-02") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate f = from == null ? clock.today() : from;
        LocalDate t = to == null ? f : to;
        if (t.isBefore(f) || t.toEpochDay() - f.toEpochDay() + 1 > MAX_DAYS) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, "기간은 from ≤ to, 최대 " + MAX_DAYS + "일입니다.");
        }
        return ApiResponse.ok(jdbc.sql(selectHistory)
                .param("postId", postId)
                .param("fromTs", clock.at(f, 0))
                .param("toTs", clock.at(t.plusDays(1), 0))
                .query(CongestionPoint.class).list());
    }
}
