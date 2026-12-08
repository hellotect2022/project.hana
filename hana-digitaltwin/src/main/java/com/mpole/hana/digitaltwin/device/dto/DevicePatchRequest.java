package com.mpole.hana.digitaltwin.device.dto;

import com.mpole.hana.common.constant.ConnectionState;
import com.mpole.hana.digitaltwin.device.property.DevicePropertyInfo;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 장비 부분 수정 요청 — PATCH /api/device/{deviceId} 전용.
 *
 * <p>모든 필드는 null(생략) = 기존 값 유지. 2026-11-12 DeviceUpdateRequest 에서 분리
 * (등록 전용 필드 deviceKey·points 는 여기 없다 — 등록은 {@link DeviceCreateRequest}).</p>
 */
@Schema(description = "장비 부분 수정 요청 — 모든 필드 null(생략) = 기존 값 유지")
public record DevicePatchRequest(
        @Schema(description = "장비 이름. 바꾸면 deviceKey 가 자동 재생성됨", example = "09_12.00.00", nullable = true)
        String deviceName,

        @Schema(description = "화면 표시명. 빈 문자열(\"\")이면 비워져 화면에서 장비 이름으로 표시",
                example = "12층 실내기 1", nullable = true)
        String deviceDisplayName,

        @Schema(description = "장비 설명. null=유지 규칙만 있어 이 API 로는 비울 수 없음",
                example = "12층 히트펌프 실내기", nullable = true)
        String description,

        @Schema(description = "상세 위치(최대 255자). 빈 문자열(\"\")·공백이면 비움(NULL)",
                example = "12층 남측 회의실 천장", nullable = true)
        String locationDetail,

        @Schema(description = "활성 여부", example = "true", nullable = true)
        Boolean active,

        @Schema(description = "카테고리 ID. 소분류(depth=2)만 가능. 바꾸면 deviceKey 가 자동 재생성됨",
                example = "84", nullable = true)
        Long categoryId,

        @Schema(description = "장비 고유 속성(jsonb). 보내면 통째로 교체. 카테고리 property_type 과 타입이 같아야 함",
                nullable = true)
        DevicePropertyInfo propertyInfo,

        @Schema(description = "알람 발행 스위치. false 면 event 서버가 이 장비 알람을 발행하지 않음(규칙 캐시 주기로 최대 30초 지연)",
                example = "true", nullable = true)
        Boolean alarmState,

        @Schema(description = "통신상태 수동 지정. 인프라 미소속(infraId 없음) 장비만 가능 — 소속 장비는 인프라 상태를 자동 상속",
                example = "NORMAL", nullable = true)
        ConnectionState connectionState,

        @Schema(description = "소속 인프라 지정. 해제는 이 API 로 못 함(PUT /api/device-infra/mapping 사용)",
                example = "3", nullable = true)
        Long infraId
) {
}
