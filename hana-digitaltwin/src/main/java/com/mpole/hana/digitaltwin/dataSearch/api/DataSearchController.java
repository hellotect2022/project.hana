package com.mpole.hana.digitaltwin.dataSearch.api;

import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchAlarmEventRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchAlarmEventResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchDeviceRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchDeviceResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchHistoryRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchHistoryResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchSopEventRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchSopEventResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchSopTemplateResponse;
import com.mpole.hana.digitaltwin.dataSearch.service.DataSearchService;
import com.mpole.hana.digitaltwin.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 데이터 검색 화면 API (2026-11-30).
 *
 * <pre>
 *   관제분류 드롭다운  GET  /api/device-system/all        (기존 재사용)
 *   층 드롭다운        GET  /api/unity-zones/floors       (기존 재사용)
 *   장비 목록          GET  /api/data-search/devices      (이 컨트롤러)
 *   값 이력            POST /api/data-search/value-history (이 컨트롤러)
 * </pre>
 * Swagger 문서 정리(DTO @Schema·번호 태그)는 별도 작업으로 진행 예정.
 */
@RestController
@RequestMapping("/api/data-search")
@RequiredArgsConstructor
@Tag(name = "Data Search", description = "데이터 검색 화면 API")
public class DataSearchController {

    private final DataSearchService dataSearchService;

    /** 관제분류(여러 개) → 카테고리 → 활성 장비 목록. 층·장비명 필터, 층 순(B7F→PH2F) 정렬. */
    @Operation(
            summary = "데이터 검색 장비 목록 조회",
            description = """
                    관제분류(systemIds, 여러 개 — 예 `1,2,3`)에 매핑된 카테고리의 **활성 장비**를 조회합니다.
                    floorId(층)·keyword(장비명·표시명 부분일치, 대소문자 무시)로 좁힐 수 있습니다.
                    정렬은 층 순(B7F→PH2F), 층이 없는(배치 안 된) 장비는 맨 뒤이며 floorName 이 null 입니다.
                    page 기본 0, size 기본 200·최대 1000.
                    """
    )
    @GetMapping("/devices")
    public ResponseEntity<ApiResponse<ApiResponse.PageResponse<DataSearchDeviceResponse>>> getDevices(
            @ParameterObject DataSearchDeviceRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success("데이터 검색 장비 목록 조회",
                dataSearchService.getDevices(request)));
    }

    /** SOP 상황 버튼 목록 — tbl_sop_template 중 활성 + STEP 있는 것. */
    @Operation(
            summary = "데이터 검색 SOP 상황 목록",
            description = "이벤트 검색 > SOP 탭의 상황 버튼 목록입니다. tbl_sop_template 중 **활성이고 STEP 이 1개 이상**인 템플릿을 "
                    + "template_id 순으로 반환합니다(본문이 빈 템플릿 제외). 버튼 이름은 templateName 그대로."
    )
    @GetMapping("/sop-templates")
    public ResponseEntity<ApiResponse<List<DataSearchSopTemplateResponse>>> getSopTemplates() {
        return ResponseEntity.ok(ApiResponse.success("데이터 검색 SOP 상황 목록", dataSearchService.getSopTemplates()));
    }

    /** SOP 이벤트(모의 포함) 조회 — 이벤트 탭 > SOP. */
    @Operation(
            summary = "데이터 검색 SOP 이벤트 조회",
            description = """
                    이벤트 검색 > **SOP** 목록입니다. SOP 이벤트만(sop_enabled=true) 조회하며 **모의(훈련) 이벤트도 포함**합니다(simulated 로 구분).
                    필터: templateIds(SOP 상황, 여러 개·생략=전체), floorId(위치), keyword(장비명·표시명·층·존 부분일치),
                    completed(true=완료·false=미완료·생략=전체), 기간 from~to(**날짜 yyyy-MM-dd, 필수** — KST 하루 시작·끝으로 변환).
                    이벤트 → 템플릿 연결은 발생 시점 스냅샷 outputs.sop.templateId.

                    ⚠ **steps[].status 는 추정값**입니다 — STEP 별 진행 기록이 저장되지 않아(sop_result 는 마지막 완료 1건뿐)
                    완료 이벤트는 전 STEP DONE, 미완료 이벤트는 전 STEP PENDING 으로 내려줍니다. STEP 목록은 현재 템플릿 기준.
                    **steps[].completedAt** — 클라이언트가 확인 때 보낸 sop_result.steps[] 의 같은 no 의 completedAt(STEP 완료 시각).
                    값이 있는 STEP 은 status 도 실제값 DONE 입니다. STEP 기록이 없는 이전 형식·미완료 이벤트는 null.
                    발생 최신순, page 기본 0, size 기본 50·최대 500.
                    """
    )
    @PostMapping("/sop-events")
    public ResponseEntity<ApiResponse<ApiResponse.PageResponse<DataSearchSopEventResponse>>> getSopEvents(
            @Valid @RequestBody DataSearchSopEventRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success("데이터 검색 SOP 이벤트 조회",
                dataSearchService.getSopEvents(request)));
    }

    /** 알람 이벤트(SOP·모의 제외) 조회 — 이벤트 탭 > 알람 이벤트. */
    @Operation(
            summary = "데이터 검색 알람 이벤트 조회",
            description = """
                    이벤트 탭 > **알람 이벤트** 목록입니다. **SOP 이벤트와 모의 이벤트는 항상 제외**합니다.
                    필터: systemIds(시스템타입, 여러 개·생략=전체), floorId(위치), keyword(장비명·표시명·층·존 부분일치),
                    completed(true=완료·false=미완료·생략=전체), 기간 from~to(**날짜 yyyy-MM-dd, 필수** — KST 하루 시작·끝으로 변환).
                    표 매핑: 일시=occurredAt, 시스템타입=systemName, 장비 명칭=deviceDisplayName, 발생 위치=floorName+zoneName,
                    이벤트명=ruleName, 종료 시간=ackedAt(확인 시각 — 완료 기준과 같음).
                    시스템 여러 개에 매핑된 카테고리(지열·태양광)는 systemName 에 정렬 순서가 앞선 시스템 하나만 나오며, 필터는 어느 쪽으로도 잡힙니다.
                    발생 최신순, page 기본 0, size 기본 50·최대 500.
                    """
    )
    @PostMapping("/alarm-events")
    public ResponseEntity<ApiResponse<ApiResponse.PageResponse<DataSearchAlarmEventResponse>>> getAlarmEvents(
            @Valid @RequestBody DataSearchAlarmEventRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success("데이터 검색 알람 이벤트 조회",
                dataSearchService.getAlarmEvents(request)));
    }

    /** 선택 장비들의 기간 내 값 이력 — 태그별 행, 최신순 페이징. */
    @Operation(
            summary = "데이터 검색 값 이력 조회",
            description = """
                    선택한 장비들(deviceIds, 1~100개)의 기간(from~to, **필수**) 내 값 이력을 조회합니다.
                    기간은 **날짜(yyyy-MM-dd)** 로 보내면 서버가 KST 기준 from=그 날 00:00:00, to=그 날 23:59:59.999 로 맞춥니다.
                    장비 스냅샷을 **관제점(태그)별 행**으로 펼쳐 일시 최신순으로 내려줍니다.
                    page 기본 0, size 기본 50·최대 500.
                    """
    )
    @PostMapping("/value-history")
    public ResponseEntity<ApiResponse<ApiResponse.PageResponse<DataSearchHistoryResponse>>> getValueHistory(
            @Valid @RequestBody DataSearchHistoryRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success("데이터 검색 값 이력 조회",
                dataSearchService.getHistory(request)));
    }
}
