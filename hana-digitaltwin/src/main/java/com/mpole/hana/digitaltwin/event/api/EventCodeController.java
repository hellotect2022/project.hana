package com.mpole.hana.digitaltwin.event.api;

import com.mpole.hana.digitaltwin.event.dto.EventCodeResponse;
import com.mpole.hana.digitaltwin.event.service.EventRuleService;
import com.mpole.hana.digitaltwin.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 이벤트 코드 사전 API (2026-10-30) — 클라이언트가 웹소켓 {@code eventType} 으로 오는 코드의 뜻을
 * 미리 받아 두는 용도. 규칙 관리 API({@link EventRuleController})는 임계값·채널 같은 내부 설정까지 나가서 따로 둔다.
 */
@RestController
@RequestMapping("/api/event/codes")
@RequiredArgsConstructor
@Tag(name = "Event 5. 코드", description = "이벤트 코드 사전(코드·규칙명·설명) API")
public class EventCodeController {

    private final EventRuleService eventRuleService;

    @Operation(summary = "이벤트 코드 목록",
            description = "코드당 1줄, 그 코드를 쓰는 규칙들의 이름·설명을 rules 에 담아 코드 오름차순으로 반환합니다. "
                    + "비활성(active=false)·모의 시나리오(simulated=true, SCENARIO_ 코드) 규칙도 포함합니다. "
                    + "코드를 비워 둔 규칙(웹소켓 eventType=EVENT)은 제외합니다.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<EventCodeResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success("이벤트 코드 목록", eventRuleService.codes()));
    }
}
