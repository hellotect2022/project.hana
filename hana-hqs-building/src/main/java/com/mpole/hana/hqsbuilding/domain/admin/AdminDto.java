package com.mpole.hana.hqsbuilding.domain.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;
import java.util.List;

/** 99. 관리 — 보완 데이터 요청·응답 모델. */
public final class AdminDto {

    private AdminDto() {
    }

    @Schema(description = "공간 유형")
    public enum SpaceType { SEAT, ROOM, LOCKER_GROUP, FACILITY, CONGESTION_POST }

    @Schema(description = "화면 층 매핑 1개")
    public record FloorDisplayResponse(
            @Schema(description = "층 코드", example = "PH1") String floorCode,
            @Schema(description = "화면 표기", example = "PH1") String displayName,
            @Schema(description = "연결된 오토에버 층 ID (없으면 null)", example = "null") Integer partnerFloorId,
            @Schema(description = "연결된 오토에버 층명", example = "null") String partnerFloorName,
            @Schema(description = "정렬 순서", example = "2") int sortOrder,
            @Schema(description = "화면 노출", example = "true") boolean visible,
            @Schema(description = "Unity 층 키", example = "PH1") String unityFloorKey,
            @Schema(description = "수정 시각", example = "2026-12-02T16:00:00+09:00") OffsetDateTime updatedAt
    ) {
    }

    @Schema(description = "화면 층 매핑 저장 (없으면 추가, 있으면 전체 교체)")
    public record FloorDisplayRequest(
            @Schema(description = "화면 표기", example = "PH1", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank @Size(max = 20) String displayName,
            @Schema(description = "연결할 오토에버 층 ID (tbl_floor.floor_id). 원본 층이 없으면 null", example = "36") Integer partnerFloorId,
            @Schema(description = "정렬 순서", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull Integer sortOrder,
            @Schema(description = "화면 노출 (기본 true)", example = "true") Boolean visible,
            @Schema(description = "Unity 층 키 (없으면 floorCode 사용)", example = "PH1") @Size(max = 50) String unityFloorKey
    ) {
    }

    @Schema(description = "공간 보완 정보 1개")
    public record SpaceExtResponse(
            @Schema(description = "공간 유형", example = "SEAT") String spaceType,
            @Schema(description = "공간 ID", example = "2463") long spaceId,
            @Schema(description = "공간 이름 (원본)", example = "11S-070") String spaceName,
            @Schema(description = "구역", example = "A구역") String zoneName,
            @Schema(description = "용도", example = "업무공간") String usageName,
            @Schema(description = "동", example = "본관") String buildingName,
            @Schema(description = "정원", example = "20") Integer capacity,
            @Schema(description = "사물함 격자 열 수", example = "3") Integer gridCols,
            @Schema(description = "Unity 오브젝트 키", example = "Seat_11S_070") String unityObjectKey,
            @Schema(description = "화면 제외", example = "false") boolean hidden,
            @Schema(description = "메모", example = "테스트 좌석") String memo,
            @Schema(description = "수정 시각", example = "2026-12-02T16:00:00+09:00") OffsetDateTime updatedAt
    ) {
    }

    @Schema(description = "공간 보완 정보 저장 — 전체 교체 (보내지 않은 값은 비워진다)")
    public record SpaceExtRequest(
            @Schema(description = "구역", example = "A구역") @Size(max = 50) String zoneName,
            @Schema(description = "용도", example = "업무공간") @Size(max = 50) String usageName,
            @Schema(description = "동", example = "본관") @Size(max = 50) String buildingName,
            @Schema(description = "정원 (시설·회의실)", example = "20") @PositiveOrZero Integer capacity,
            @Schema(description = "사물함 격자 열 수", example = "3") @Min(1) @Max(50) Integer gridCols,
            @Schema(description = "Unity 오브젝트 키", example = "Seat_11S_070") @Size(max = 100) String unityObjectKey,
            @Schema(description = "화면 제외 (기본 false)", example = "false") Boolean hidden,
            @Schema(description = "메모", example = "테스트 좌석") @Size(max = 200) String memo
    ) {
    }

    @Schema(description = "공간 보완 정보 일괄 저장 1건")
    public record SpaceExtBulkItem(
            @Schema(description = "공간 유형", example = "SEAT", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull SpaceType spaceType,
            @Schema(description = "공간 ID", example = "2463", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Long spaceId,
            @Schema(description = "저장할 값", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Valid SpaceExtRequest value
    ) {
    }

    @Schema(description = "일괄 저장 결과")
    public record BulkResult(
            @Schema(description = "저장 건수", example = "120") int saved,
            @Schema(description = "원본에 없는 공간이라 건너뛴 항목 (유형:ID)", example = "[\"SEAT:999999\"]") List<String> skipped
    ) {
    }

    @Schema(description = "코드 표시명 저장")
    public record CodeRequest(
            @Schema(description = "표시명", example = "벤치형", requiredMode = Schema.RequiredMode.REQUIRED) @NotBlank @Size(max = 50) String codeName,
            @Schema(description = "정렬 순서 (기본 0)", example = "1") Integer sortOrder
    ) {
    }
}
