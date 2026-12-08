package com.mpole.hana.digitaltwin.event.dto;

import java.util.List;

/**
 * 이벤트 코드 사전 1줄 — {@code GET /api/event/codes} (2026-10-30).
 *
 * <p>{@code event_code} 는 규칙마다 붙고 유일하지 않다(여러 규칙이 {@code WC_CLEAN} 을 같이 쓸 수 있다).
 * 그래서 코드당 1줄로 묶고, 그 코드를 쓰는 규칙들의 이름·설명을 {@code rules} 에 담는다.</p>
 *
 * @param eventCode 이벤트 코드 — 웹소켓 봉투의 {@code eventType}, {@code tbl_event.event_code} 와 같은 값
 * @param rules     이 코드를 쓰는 규칙들(최신 등록순)
 */
public record EventCodeResponse(
        String eventCode,
        List<Rule> rules
) {

    /**
     * @param active    false 면 지금은 평가하지 않는 규칙
     * @param simulated true 면 SOP 훈련용 모의 시나리오 규칙({@code SCENARIO_} 코드)
     */
    public record Rule(
            Long ruleId,
            String ruleName,
            String description,
            Boolean active,
            boolean simulated
    ) {
    }
}
