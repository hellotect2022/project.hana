package com.mpole.hana.digitaltwin.device.dto;

import com.mpole.hana.digitaltwin.device.property.DevicePropertyInfo;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 장비 등록 요청 — POST /api/device 전용.
 *
 * <p>2026-11-12 DeviceUpdateRequest 에서 분리. 등록과 수정이 한 DTO 를 쓰면서 필드마다 쓰임이 달라
 * 문서가 오해를 낳았다. 수정은 {@link DevicePatchRequest}.</p>
 */
@Schema(description = "장비 등록 요청")
public record DeviceCreateRequest(
        @Schema(description = "장비 이름(내부 식별용 원본명)", example = "09_12.00.00")
        String deviceName,

        @Schema(description = "화면 표시명. 생략하면 화면에서 장비 이름으로 표시", example = "12층 실내기 1", nullable = true)
        String deviceDisplayName,

        @Schema(description = "장비 키. 이미 있는 키면 오류. 관례: 대분류코드_중분류코드_소분류코드_장비이름",
                example = "HSE_CHLG_IAC_09_12.00.00")
        String deviceKey,

        @Schema(description = "장비 설명", example = "12층 히트펌프 실내기", nullable = true)
        String description,

        @Schema(description = "상세 위치(자유 입력, 최대 255자). 생략·빈 문자열이면 NULL 로 저장",
                example = "12층 남측 회의실 천장", nullable = true)
        String locationDetail,

        @Schema(description = "활성 여부", example = "true")
        Boolean active,

        @Schema(description = "카테고리 ID. 소분류(depth=2)만 가능", example = "84")
        Long categoryId,

        @Schema(description = "장비 고유 속성(jsonb). type 판별자로 구분(CCTV 등). 카테고리 property_type 과 타입이 같아야 함",
                nullable = true)
        DevicePropertyInfo propertyInfo,

        @Schema(description = "함께 등록할 포인트 목록. 이미 있는 point_key 면 오류", nullable = true)
        List<DevicePointRegisterItem> points
) {
}
