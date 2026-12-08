package com.mpole.hana.hqsbuilding.domain.locker;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public final class LockerDto {

    private LockerDto() {
    }

    @Schema(description = "사물함 그룹 1개 (3D 표시 단위)")
    public record LockerGroupItem(
            @Schema(description = "그룹 ID", example = "32") long groupId,
            @Schema(description = "그룹명", example = "11C-L4") String groupName,
            @Schema(description = "층 코드", example = "11F") String floorCode,
            @Schema(description = "층 표기", example = "11F") String floorName,
            @Schema(description = "Unity 오브젝트 키 — 보완 데이터가 없으면 그룹명", example = "11C-L4") String unityObjectKey,
            @Schema(description = "칸 수", example = "60") int total,
            @Schema(description = "사용 가능(enabled) 칸 수", example = "60") int enabledCount,
            @Schema(description = "사용 중 칸 수 — usageDataAvailable=false 면 0", example = "0") int inUse,
            @Schema(description = "이용 데이터 제공 여부 (현재 false — 오토에버 사물함 이용정보 구조 미확인)", example = "false") boolean usageDataAvailable
    ) {
    }

    /** select-groups 행 */
    public record GroupRow(long groupId, String groupName, String floorCode, String floorName, String unityObjectKey,
                           int total, int enabledCount) {
    }

    @Schema(description = "사물함 그룹 팝업 — 번호 격자")
    public record LockerGroupDetail(
            @Schema(description = "그룹 ID", example = "32") long groupId,
            @Schema(description = "그룹명", example = "11C-L4") String groupName,
            @Schema(description = "층 코드", example = "11F") String floorCode,
            @Schema(description = "격자 열 수 (보완 데이터, 기본 3)", example = "3") int gridCols,
            @Schema(description = "공석 수 — usageDataAvailable=false 면 null", example = "null") Integer vacantCount,
            @Schema(description = "이용 데이터 제공 여부", example = "false") boolean usageDataAvailable,
            @Schema(description = "칸 목록 (번호순)") List<LockerCell> cells
    ) {
    }

    /** select-group 행 */
    public record GroupHeaderRow(long groupId, String groupName, String floorCode, String floorName,
                                 String unityObjectKey, int gridCols) {
    }

    @Schema(description = "사물함 칸 1개")
    public record LockerCell(
            @Schema(description = "사물함 칸 ID", example = "1788") long lockerId,
            @Schema(description = "격자 번호 — 이름 끝 번호 (11C-L4-0009 → 9)", example = "9") Integer no,
            @Schema(description = "칸 이름", example = "11C-L4-0009") String rowName,
            @Schema(description = "유형 코드 PERS·TEAM", example = "PERS") String typeCode,
            @Schema(description = "유형 표시명", example = "PERS") String typeName,
            @Schema(description = "상태 — UNKNOWN(이용정보 미제공) · DISABLED(사용불가). 이용정보가 확보되면 IN_USE·VACANT", example = "UNKNOWN") String status
    ) {
    }

    /** select-cells 행 */
    public record CellRow(long lockerId, String rowName, String typeCode, String typeName, boolean enabled) {
    }

    @Schema(description = "미사용 사물함 1건 (예정 형식)")
    public record LockerUnusedItem(
            @Schema(description = "순위", example = "1") int rank,
            @Schema(description = "사물함 칸 ID", example = "1788") long lockerId,
            @Schema(description = "칸 이름", example = "11C-L4-0009") String rowName,
            @Schema(description = "사유 LONG_UNUSED(장기 미사용)·ASSIGNED_UNUSED(배정 후 미사용)·UNASSIGNED(미배정)·NEVER_USED(이용 이력 없음)",
                    example = "LONG_UNUSED") String reason,
            @Schema(description = "미사용 일수", example = "14") Integer unusedDays
    ) {
    }

    @Schema(description = "사물함 미사용 현황 (장기 미사용 TOP 등) — 현재 미제공")
    public record LockerUnused(
            @Schema(description = "미사용 사물함 총수 — 미제공이면 null", example = "null") Integer unusedTotal,
            @Schema(description = "미사용 순위 (미제공이면 빈 목록)") List<LockerUnusedItem> items,
            @Schema(description = "이용 데이터 제공 여부 — 배정일·최근 사용일이 오토에버 응답에 있어야 계산 가능 (Gap L2)", example = "false") boolean usageDataAvailable
    ) {
    }
}
