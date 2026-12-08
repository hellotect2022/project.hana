package com.mpole.hana.digitaltwin.external.hqs.wc;

import com.mpole.hana.digitaltwin.external.hqs.common.HqsApiResponse;
import com.mpole.hana.digitaltwin.external.hqs.wc.dto.HqsWcButtonActionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HQS → 우리: 화장실 물리버튼 조치 결과 수신 (2026-10-30).
 *
 * <p>보안은 별도 설정이 필요 없다 — {@code SecurityConfig} 의
 * {@code /api/v1/hqs/**  hasAnyRole("ADMIN","HQS")} 를 그대로 상속받는다.</p>
 */
@RestController
@RequestMapping("/api/v1/hqs")
@RequiredArgsConstructor
@Tag(name = "HQS WC", description = "화장실 부스 재실 현황 — 장비 그룹 기준")
public class HqsWcButtonActionController {

    private final HqsWcButtonActionService hqsWcButtonActionService;

    @PostMapping("/wcButtonAction")
    @Operation(summary = "물리버튼 조치 결과 수신",
            description = "버튼 장비명(deviceName) 기준으로 조치현황·조치일시·관계사·부서·조치자를 "
                    + "장비당 1행으로 덮어쓴다(이력 없음). 조치현황은 받은 값 그대로 저장한다. "
                    + "조치일시(actionAt)는 ISO-8601 오프셋 필수(2026-10-22T10:46:00+09:00), 조치대기면 생략. "
                    + "없는 장비명·일시 형식 오류는 IF110, 같은 이름 장비가 여럿이면 IF310.")
    public ResponseEntity<HqsApiResponse<Void>> receiveAction(
            @Valid @RequestBody HqsWcButtonActionRequest request) {
        hqsWcButtonActionService.save(request);
        return ResponseEntity.ok(HqsApiResponse.success(null));
    }
}
