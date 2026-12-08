package com.mpole.hana.digitaltwin.dataSearch.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 데이터 검색 — 알람 이벤트 1행 (2026-11-30).
 *
 * <pre>
 *   일시        occurredAt
 *   시스템타입   systemName — 카테고리가 시스템 여러 개에 매핑돼 있으면 정렬 순서가 앞선 하나
 *   장비 명칭   deviceDisplayName (없으면 deviceName)
 *   발생 위치   floorName + zoneName (따로 내려준다 — 화장실 존 이름은 이미 층으로 시작해 화면이 조합)
 *   이벤트명    ruleName
 *   종료 시간   ackedAt (확인 = 종료. 사건형은 발생과 동시에 자동 확인)
 * </pre>
 */
@Schema(description = "알람 이벤트 1행")
public record DataSearchAlarmEventResponse(
        @Schema(description = "이벤트 ID") UUID eventId,
        @Schema(description = "발생 시각(일시)") OffsetDateTime occurredAt,
        @Schema(description = "시스템 ID", example = "4") Long systemId,
        @Schema(description = "시스템타입", example = "화장실 조명") String systemName,
        @Schema(description = "장비 ID", example = "12345") Long deviceId,
        @Schema(description = "장비명", example = "WC-1F-M02-B01") String deviceName,
        @Schema(description = "장비 표시명(장비 명칭)", example = "1F 남자화장실02_부스01 버튼") String deviceDisplayName,
        @Schema(description = "층(발생 위치)", example = "1F", nullable = true) String floorName,
        @Schema(description = "존(발생 위치)", example = "1F 남자화장실02_부스01", nullable = true) String zoneName,
        @Schema(description = "이벤트명(규칙 이름)", example = "화장실-청소요청") String ruleName,
        @Schema(description = "이벤트 코드", example = "WC_CLEAN", nullable = true) String eventCode,
        @Schema(description = "레벨", nullable = true) String level,
        @Schema(description = "종료 시간 = 확인 시각. null 이면 미완료", nullable = true) OffsetDateTime ackedAt,
        @Schema(description = "완료 여부 (ackedAt != null)") boolean completed
) {
}
