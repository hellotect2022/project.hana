package com.mpole.hana.hqsbuilding.domain.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/** 00. 공통 API 응답 모델. */
public final class CommonDto {

    private CommonDto() {
    }

    @Schema(description = "화면 층 1개")
    public record FloorResponse(
            @Schema(description = "층 코드 — 다른 API 의 floor 파라미터 값", example = "11F") String floorCode,
            @Schema(description = "화면 표기", example = "11F") String displayName,
            @Schema(description = "정렬 순서 (작을수록 위)", example = "7") int sortOrder,
            @Schema(description = "Unity 층 오브젝트 키 (없으면 floorCode 사용)", example = "11F") String unityFloorKey,
            @Schema(description = "좌석 수", example = "278") long seatCount,
            @Schema(description = "회의실 수", example = "18") long roomCount,
            @Schema(description = "사물함 그룹 수", example = "4") long lockerGroupCount,
            @Schema(description = "복지시설 수", example = "0") long facilityCount
    ) {
    }

    /** select-floors.sql 행 */
    public record FloorRow(String floorCode, String displayName, int sortOrder, String unityFloorKey,
                           Integer partnerFloorId, long seatCount, long roomCount, long lockerGroupCount,
                           long facilityCount) {
    }

    @Schema(description = "서비스 상태 — 화면 상단 표시. 오토에버 동기화가 제때 되고 있는지로 판단")
    public record ServiceStatus(
            @Schema(description = "종합 OK(전부 정상) · DELAYED(지연 잡 있음) · NO_DATA(동기화 기록 없음)", example = "OK") String overall,
            @Schema(description = "이 서버에서 주기 동기화가 켜져 있는지 (app.sync.enabled)", example = "true") boolean syncEnabled,
            @Schema(description = "판정 시각", example = "2026-12-02T16:00:05+09:00") OffsetDateTime checkedAt,
            @Schema(description = "잡별 상태") List<JobStatus> jobs
    ) {
    }

    @Schema(description = "동기화 잡 1개 상태")
    public record JobStatus(
            @Schema(description = "잡 이름", example = "USAGE_SEAT") String job,
            @Schema(description = "OK · DELAYED · NO_DATA · INFO(판정 대상 아님)", example = "OK") String status,
            @Schema(description = "판정 기준 — 마지막 성공이 이 시간(분) 안이면 OK", example = "15") Integer thresholdMinutes,
            @Schema(description = "마지막 성공 시각", example = "2026-12-02T15:55:00+09:00") OffsetDateTime lastSuccessAt,
            @Schema(description = "마지막 실행 결과 SUCCESS·FAIL·SKIP", example = "SUCCESS") String lastStatus,
            @Schema(description = "마지막 실행 메시지 (실패 사유 등)", example = "slot=15:55") String lastMessage
    ) {
    }

    /** select-sync-status.sql 행 */
    public record SyncStatusRow(String jobName, OffsetDateTime lastSuccessAt, OffsetDateTime lastRunAt,
                                String lastStatus, String lastMessage) {
    }

    @Schema(description = "코드 1개 (유형 코드의 표시명)")
    public record CodeResponse(
            @Schema(description = "코드 그룹 SEAT_TYPE·ROOM_TYPE·LOCKER_TYPE·SEAT_USAGE·RESERVATION_STATUS", example = "SEAT_TYPE") String codeGroup,
            @Schema(description = "코드", example = "BENCH") String code,
            @Schema(description = "표시명 (의미 미확인 코드는 코드 그대로)", example = "BENCH") String codeName,
            @Schema(description = "정렬 순서", example = "1") int sortOrder
    ) {
    }

    @Schema(description = "검색 대상 유형")
    public enum SearchType { SEAT, ROOM, LOCKER, FACILITY }

    @Schema(description = "검색 결과 1건")
    public record SearchItem(
            @Schema(description = "유형 SEAT·ROOM·LOCKER·FACILITY", example = "SEAT") String type,
            @Schema(description = "ID (유형별 원본 ID — 좌석 seatId, 회의실 roomId, 사물함 칸 lockerId, 시설 facilityId)", example = "2463") long id,
            @Schema(description = "이름", example = "11S-070") String name,
            @Schema(description = "층 코드", example = "11F") String floorCode,
            @Schema(description = "층 표기", example = "11F") String floorName,
            @Schema(description = "구역 (보완 데이터, 없으면 null)", example = "A구역") String zoneName,
            @Schema(description = "용도 (보완 데이터, 없으면 null)", example = "업무공간") String usageName,
            @Schema(description = "현재 이용 부서 (좌석만)", example = "준법지원부") String departmentName,
            @Schema(description = "상태 — 좌석 IN_USE·RESERVED·VACANT / 시설 OPEN·CLOSED / 회의실·사물함 UNKNOWN(이용정보 미제공)·DISABLED",
                    example = "IN_USE") String status
    ) {
    }

    /** search-*.sql 행 (total_count = 전체 결과 수) */
    public record SearchRow(String type, long id, String name, String floorCode, String floorName, String zoneName,
                            String usageName, String departmentName, String status, long totalCount) {
        public SearchItem toItem() {
            return new SearchItem(type, id, name, floorCode, floorName, zoneName, usageName, departmentName, status);
        }
    }
}
