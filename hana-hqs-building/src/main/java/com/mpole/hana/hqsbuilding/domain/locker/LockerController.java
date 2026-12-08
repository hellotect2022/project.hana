package com.mpole.hana.hqsbuilding.domain.locker;

import com.mpole.hana.hqsbuilding.domain.common.FloorResolver;
import com.mpole.hana.hqsbuilding.domain.common.FloorScope;
import com.mpole.hana.hqsbuilding.domain.common.PeriodResolver;
import com.mpole.hana.hqsbuilding.domain.common.dto.SpaceSummary;
import com.mpole.hana.hqsbuilding.domain.common.dto.UsageStats;
import com.mpole.hana.hqsbuilding.domain.common.DateRange;
import com.mpole.hana.hqsbuilding.domain.locker.LockerDto.*;
import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 03. 사물함. 기준정보(그룹·칸)는 제공, 이용 관련 값은 오토에버 사물함 이용정보 구조가 확인될 때까지
 * usageDataAvailable=false 로 비워 둔다 (Gap L1·L2). 응답 형식은 고정이라 Unity 는 지금 연동해 둘 수 있다.
 */
@Tag(name = "03. 사물함", description = "사물함 탭 — 그룹(3D) · 그룹 팝업 번호 격자 · 운영 현황 · 사용 통계 · 미사용. "
        + "※ 이용 데이터 미제공(usageDataAvailable=false) — 오토에버 이용정보 확보 후 값이 채워진다")
@RestController
@RequestMapping("/api/v1/lockers")
public class LockerController {

    private static final Pattern TRAILING_NO = Pattern.compile("(\\d+)$");

    private final JdbcClient jdbc;
    private final FloorResolver floors;
    private final PeriodResolver periods;
    private final String selectGroups;
    private final String selectGroup;
    private final String selectCells;

    public LockerController(JdbcClient jdbc, SqlLoader sql, FloorResolver floors, PeriodResolver periods) {
        this.jdbc = jdbc;
        this.floors = floors;
        this.periods = periods;
        this.selectGroups = sql.get("locker/select-groups");
        this.selectGroup = sql.get("locker/select-group");
        this.selectCells = sql.get("locker/select-cells");
    }

    @Operation(summary = "03.01 사물함 그룹 목록", description = "3D 표시 단위. 칸 수 · 사용 가능 칸 수. inUse 는 이용정보 확보 전까지 0")
    @GetMapping("/groups")
    public ApiResponse<List<LockerGroupItem>> groups(
            @Parameter(description = "층 코드 (기본 ALL)", example = "11F") @RequestParam(defaultValue = "ALL") String floor) {
        return ApiResponse.ok(findGroups(floor).stream()
                .map(g -> new LockerGroupItem(g.groupId(), g.groupName(), g.floorCode(), g.floorName(), g.unityObjectKey(),
                        g.total(), g.enabledCount(), 0, false))
                .toList());
    }

    @Operation(summary = "03.02 사물함 그룹 상세(팝업)", description = "번호 격자. no = 이름 끝 번호, gridCols = 열 수(보완 데이터, 기본 3)")
    @GetMapping("/groups/{groupId}")
    public ApiResponse<LockerGroupDetail> group(
            @Parameter(description = "그룹 ID", example = "32") @PathVariable long groupId) {
        GroupHeaderRow h = jdbc.sql(selectGroup).param("groupId", groupId).query(GroupHeaderRow.class).optional()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "사물함 그룹이 없습니다: " + groupId));
        List<LockerCell> cells = jdbc.sql(selectCells).param("groupId", groupId).query(CellRow.class).list().stream()
                .map(c -> new LockerCell(c.lockerId(), trailingNo(c.rowName()), c.rowName(), c.typeCode(), c.typeName(),
                        c.enabled() ? "UNKNOWN" : "DISABLED"))
                .toList();
        return ApiResponse.ok(new LockerGroupDetail(h.groupId(), h.groupName(), h.floorCode(), h.gridCols(), null, false, cells));
    }

    @Operation(summary = "03.03 사물함 운영 현황", description = "전체(사용 가능 칸) 수만 제공. 사용·미사용·사용률은 이용정보 확보 전까지 0 (usageDataAvailable=false)")
    @GetMapping("/summary")
    public ApiResponse<SpaceSummary> summary(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor) {
        int total = findGroups(floor).stream().mapToInt(GroupRow::enabledCount).sum();
        return ApiResponse.ok(new SpaceSummary(total, 0, 0, total, SpaceSummary.rate(0, 0), false, null));
    }

    @Operation(summary = "03.04 사물함 사용 통계·추이", description = "응답 형식만 고정 — 이용정보 확보 전까지 값 없음 (usageDataAvailable=false). 기간 from~to (양끝 포함, 최대 366일)")
    @GetMapping("/stats")
    public ApiResponse<UsageStats> stats(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "시작일 yyyy-MM-dd (포함)", example = "2026-11-26", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일 yyyy-MM-dd (포함)", example = "2026-12-02", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        floors.resolve(floor);   // 층 코드 검증
        DateRange r = periods.resolve(from, to);
        return ApiResponse.ok(UsageStats.unavailable(r.from(), r.to()));
    }

    @Operation(summary = "03.05 사물함 미사용 현황", description = "장기 미사용 TOP 등 — 배정일·최근 사용일 데이터가 없어 현재 미제공 (Gap L2)")
    @GetMapping("/unused")
    public ApiResponse<LockerUnused> unused(
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "건수", example = "5") @RequestParam(defaultValue = "5") int limit) {
        floors.resolve(floor);
        return ApiResponse.ok(new LockerUnused(null, List.of(), false));
    }

    private List<GroupRow> findGroups(String floor) {
        FloorScope scope = floors.resolve(floor);
        if (scope.isEmpty()) {
            return List.of();
        }
        return jdbc.sql(selectGroups).param("floorIds", scope.partnerFloorIds()).query(GroupRow.class).list();
    }

    static Integer trailingNo(String rowName) {
        if (rowName == null) {
            return null;
        }
        Matcher m = TRAILING_NO.matcher(rowName);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }
}
