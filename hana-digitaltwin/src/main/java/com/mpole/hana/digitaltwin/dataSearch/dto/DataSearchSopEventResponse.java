package com.mpole.hana.digitaltwin.dataSearch.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 데이터 검색 — SOP 이벤트 1행 (2026-11-30).
 *
 * <p><b>STEP 상태는 추정값이다(A안, 2026-11-30 결정).</b> STEP 별 진행 기록은 저장되지 않고
 * ({@code sop_result} 는 마지막 완료 1건뿐), 완료 = SOP 를 끝까지 마친 것이므로
 * 완료 이벤트는 모든 STEP {@code DONE}, 미완료 이벤트는 모든 STEP {@code PENDING} 으로 내려준다.
 * STEP 목록(no·title)은 <b>현재</b> 템플릿 본문 기준이다. 나중에 STEP 기록을 저장하게 되면 status 만 실제값으로 바뀐다.</p>
 *
 * <p><b>STEP 완료 시각(2026-12-07)</b> — 클라이언트가 확인 때 보내는 {@code sop_result.steps[]} 에 STEP 별
 * {@code completedAt} 이 담기게 되어, 같은 {@code no} 의 값을 {@link Step#completedAt()} 으로 내려준다.
 * 완료 시각이 있는 STEP 은 status 도 실제값 DONE 이다. 없으면(이전 형식) 위 추정 규칙 그대로.</p>
 */
@Schema(description = "SOP 이벤트 1행")
public record DataSearchSopEventResponse(
        @Schema(description = "이벤트 ID") UUID eventId,
        @Schema(description = "발생 시각(일시)") OffsetDateTime occurredAt,
        @Schema(description = "SOP 템플릿 ID", example = "5", nullable = true) Long templateId,
        @Schema(description = "SOP 상황(템플릿 이름)", example = "정전/복전 SOP", nullable = true) String templateName,
        @Schema(description = "장비 ID", nullable = true) Long deviceId,
        @Schema(description = "장비명", nullable = true) String deviceName,
        @Schema(description = "장비 표시명(장비 명칭)", nullable = true) String deviceDisplayName,
        @Schema(description = "층(발생 위치)", example = "B1F", nullable = true) String floorName,
        @Schema(description = "존(발생 위치)", nullable = true) String zoneName,
        @Schema(description = "규칙 이름", nullable = true) String ruleName,
        @Schema(description = "모의(훈련) 이벤트 여부 — 화면 '모의' 배지") boolean simulated,
        @Schema(description = "이벤트 완료시간 = 확인 시각(SOP 완료). null 이면 미완료", nullable = true) OffsetDateTime ackedAt,
        @Schema(description = "완료 상태 (ackedAt != null)") boolean completed,
        @Schema(description = "STEP 목록 — 템플릿 STEP 순서대로. completedAt 이 있으면 status=DONE(실제값), "
                + "없으면 추정값(완료 이벤트=DONE, 미완료=PENDING)")
        List<Step> steps
) {

    @Schema(description = "SOP STEP 1개")
    public record Step(
            @Schema(description = "STEP 번호", example = "1") int no,
            @Schema(description = "STEP 제목", example = "정전 상황 발생") String title,
            @Schema(description = "상태 DONE(완료) / PENDING(미완료)", example = "DONE") String status,
            @Schema(description = "STEP 완료 시각 — sop_result.steps[].completedAt(같은 no). "
                    + "STEP 기록이 없는 이전 형식·미완료 이벤트는 null", nullable = true)
            OffsetDateTime completedAt
    ) {
    }
}
