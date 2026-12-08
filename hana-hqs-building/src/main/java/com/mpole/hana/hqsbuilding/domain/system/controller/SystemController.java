package com.mpole.hana.hqsbuilding.domain.system.controller;

import com.mpole.hana.hqsbuilding.domain.system.dto.DbInfoResponse;
import com.mpole.hana.hqsbuilding.domain.system.dto.ErrorCodeResponse;
import com.mpole.hana.hqsbuilding.domain.system.service.SystemService;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 시스템 정보 API.
 * TODO: 인증(표준 §8) 적용 후 db-info 는 관리자 전용으로. error-codes 는 공개 유지(프론트가 코드 목록을 받아 감).
 */
@Tag(name = "00. 시스템", description = "DB 접속 확인 · 에러 코드 목록 (응답 형식 · 에러 코드 표는 문서 상단 참고)")
@RestController
@RequestMapping("/api/v1/system")
@RequiredArgsConstructor
public class SystemController {

    private final SystemService systemService;

    @Operation(summary = "00.1 DB 접속 확인", description = "현재 DB 이름 · 버전 · 서버 시각")
    @GetMapping("/db-info")
    public ApiResponse<DbInfoResponse> dbInfo() {
        return ApiResponse.ok(systemService.getDbInfo());
    }

    @Operation(summary = "00.2 에러 코드 목록", description = "서버에 정의된 모든 에러 코드 (번호 순). group 으로 거를 수 있다 (예: CommonErrorCode)")
    @GetMapping("/error-codes")
    public ApiResponse<List<ErrorCodeResponse>> errorCodes(@RequestParam(required = false) String group) {
        return ApiResponse.ok(systemService.getErrorCodes(group));
    }
}
