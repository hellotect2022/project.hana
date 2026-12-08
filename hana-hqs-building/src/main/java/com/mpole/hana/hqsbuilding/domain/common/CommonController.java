package com.mpole.hana.hqsbuilding.domain.common;

import com.mpole.hana.hqsbuilding.domain.common.dto.CommonDto.*;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import com.mpole.hana.hqsbuilding.global.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "00. 공통", description = "층 목록 · 통합검색 · 서비스 상태 · 코드표")
@RestController
@RequestMapping("/api/v1")
public class CommonController {

    private final CommonService service;

    public CommonController(CommonService service) {
        this.service = service;
    }

    @Operation(summary = "00.01 층 목록",
            description = "좌측 층 메뉴. 화면 순서대로 전층(ALL)·PH2·PH1·15F…B7F. floorCode 를 다른 API 의 floor 파라미터로 쓴다. "
                    + "PH 층은 오토에버 층 목록에 없어 공간 수가 0 이다.")
    @GetMapping("/floors")
    public ApiResponse<List<FloorResponse>> floors() {
        return ApiResponse.ok(service.getFloors());
    }

    @Operation(summary = "00.02 통합검색",
            description = "상단 검색. type 을 고르고 keyword 로 이름을 찾는다 (좌석은 이용 부서명도 검색). 대소문자 무시, 부분 일치.")
    @GetMapping("/search")
    public ApiResponse<PageResponse<SearchItem>> search(
            @Parameter(description = "검색 유형", example = "SEAT") @RequestParam SearchType type,
            @Parameter(description = "검색어", example = "11S") @RequestParam String keyword,
            @Parameter(description = "층 코드 (기본 ALL)", example = "ALL") @RequestParam(defaultValue = "ALL") String floor,
            @Parameter(description = "페이지 (0부터)", example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "페이지 크기 1~100", example = "20") @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.search(type, keyword, floor, page, size));
    }

    @Operation(summary = "00.03 서비스 상태",
            description = "상단 '서비스 상태'. 오토에버 동기화가 기준 시간 안에 성공했는지로 판단한다. overall 이 OK 가 아니면 데이터가 오래됐을 수 있다.")
    @GetMapping("/system/status")
    public ApiResponse<ServiceStatus> status() {
        return ApiResponse.ok(service.getStatus());
    }

    @Operation(summary = "00.04 코드표", description = "유형 코드의 표시명 (좌석·회의실·사물함 유형, 이용 상태, 예약 상태). group 을 비우면 전체")
    @GetMapping("/codes")
    public ApiResponse<List<CodeResponse>> codes(
            @Parameter(description = "코드 그룹 (선택)", example = "SEAT_TYPE") @RequestParam(required = false) String group) {
        return ApiResponse.ok(service.getCodes(group));
    }
}
