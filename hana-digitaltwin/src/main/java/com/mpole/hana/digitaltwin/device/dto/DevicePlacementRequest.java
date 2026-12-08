package com.mpole.hana.digitaltwin.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 장비 배치 저장 요청 — PUT /api/device/placement(·/bulk). 필드마다 덮어쓰기 규칙이 다르니 설명 참고. */
@Schema(description = "장비 배치 저장 요청 — 필드마다 덮어쓰기 규칙이 다름")
public record DevicePlacementRequest(
        @Schema(description = "배치할 장비 ID", example = "29791")
        @NotNull Long deviceId,

        @Schema(description = "장비 이름. ⚠ 보낸 값으로 항상 덮어씀(바꿀 생각이 없어도 현재 이름을 보내야 함)",
                example = "09_12.00.00")
        @NotBlank String deviceName,

        @Schema(description = "장비 설명. ⚠ 보낸 값으로 항상 덮어씀 — null·생략이면 기존 설명이 지워짐",
                example = "12층 히트펌프 실내기", nullable = true)
        String description,

        @Schema(description = "상세 위치. null·생략=유지, 빈 문자열(\"\")·공백=비움(NULL)",
                example = "12층 남측 회의실 천장", nullable = true)
        String locationDetail,

        @Schema(description = "배치할 존(tbl_unity_zone) ID. ⚠ null·생략이면 존 연결이 해제됨", example = "120", nullable = true)
        Long unityZoneId,

        @Schema(description = "위치 X. null=유지", example = "12.5", nullable = true) Float posX,
        @Schema(description = "위치 Y. null=유지", example = "0.0", nullable = true) Float posY,
        @Schema(description = "위치 Z. null=유지", example = "-3.2", nullable = true) Float posZ,
        @Schema(description = "회전 X(도). null=유지", example = "0", nullable = true) Float rotX,
        @Schema(description = "회전 Y(도). null=유지", example = "90", nullable = true) Float rotY,
        @Schema(description = "회전 Z(도). null=유지", example = "0", nullable = true) Float rotZ,
        @Schema(description = "스케일 X. null=유지", example = "1", nullable = true) Float scaleX,
        @Schema(description = "스케일 Y. null=유지", example = "1", nullable = true) Float scaleY,
        @Schema(description = "스케일 Z. null=유지", example = "1", nullable = true) Float scaleZ
) {
}
