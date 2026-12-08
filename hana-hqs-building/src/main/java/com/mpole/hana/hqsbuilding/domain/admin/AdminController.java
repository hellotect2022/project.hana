package com.mpole.hana.hqsbuilding.domain.admin;

import com.mpole.hana.hqsbuilding.domain.admin.AdminDto.*;
import com.mpole.hana.hqsbuilding.domain.common.CommonRepository;
import com.mpole.hana.hqsbuilding.domain.common.dto.CommonDto.CodeResponse;
import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.global.filter.AdminKeyHeader;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 보완 데이터 관리 — 오토에버 API 에 없는 값(층 표시·PH 연결, 구역·용도·동, 정원, 사물함 격자, Unity 키, 숨김, 코드 표시명).
 * {@code X-Admin-Key} 필요. 동기화는 이 테이블들을 건드리지 않는다.
 */
@Tag(name = "99. 관리 — 보완 데이터", description = "오토에버 API 에 없는 값 등록. 헤더 X-Admin-Key 필요 (Unity 클라이언트 미사용)")
@Validated
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminRepository repo;
    private final CommonRepository common;

    public AdminController(AdminRepository repo, CommonRepository common) {
        this.repo = repo;
        this.common = common;
    }

    @Operation(summary = "99.01 화면 층 매핑 조회", description = "숨김 포함 전체. partnerFloorId 로 오토에버 층과 연결된다")
    @AdminKeyHeader
    @GetMapping("/floors")
    public ApiResponse<List<FloorDisplayResponse>> floors() {
        return ApiResponse.ok(repo.findFloorDisplays());
    }

    @Operation(summary = "99.02 화면 층 매핑 저장", description = "표시명 · 정렬 · 노출 · PH 층 연결 · Unity 층 키. 없는 floorCode 면 새로 추가")
    @AdminKeyHeader
    @PutMapping("/floors/{floorCode}")
    public ApiResponse<Void> saveFloor(
            @Parameter(description = "층 코드 (대문자로 저장)", example = "PH1") @PathVariable @Size(max = 10) String floorCode,
            @Valid @RequestBody FloorDisplayRequest body) {
        repo.upsertFloorDisplay(floorCode.trim().toUpperCase(), body);
        return ApiResponse.ok();
    }

    @Operation(summary = "99.03 공간 보완 정보 조회", description = "등록된 보완 정보 목록. type 을 비우면 전체")
    @AdminKeyHeader
    @GetMapping("/space-ext")
    public ApiResponse<List<SpaceExtResponse>> spaceExt(
            @Parameter(description = "공간 유형 (선택)", example = "SEAT") @RequestParam(required = false) SpaceType type) {
        return ApiResponse.ok(repo.findSpaceExt(type));
    }

    @Operation(summary = "99.04 공간 보완 정보 저장", description = "구역 · 용도 · 동 · 정원 · 격자 열 · Unity 키 · 숨김 · 메모. 전체 교체(보내지 않은 값은 비워진다)")
    @AdminKeyHeader
    @PutMapping("/space-ext/{type}/{id}")
    public ApiResponse<Void> saveSpaceExt(
            @Parameter(description = "공간 유형", example = "SEAT") @PathVariable SpaceType type,
            @Parameter(description = "공간 ID (유형별 원본 ID)", example = "2463") @PathVariable long id,
            @Valid @RequestBody SpaceExtRequest body) {
        if (!repo.spaceExists(type, id)) {
            throw new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "공간이 없습니다: " + type + ":" + id);
        }
        repo.upsertSpaceExt(type, id, body);
        return ApiResponse.ok();
    }

    @Operation(summary = "99.05 공간 보완 정보 일괄 저장", description = "최대 5000건, 한 트랜잭션. 원본에 없는 공간은 건너뛰고 skipped 로 돌려준다")
    @AdminKeyHeader
    @Transactional
    @PutMapping("/space-ext/bulk")
    public ApiResponse<BulkResult> saveSpaceExtBulk(@RequestBody @NotEmpty @Size(max = 5000) List<@Valid SpaceExtBulkItem> items) {
        int saved = 0;
        List<String> skipped = new ArrayList<>();
        for (SpaceExtBulkItem it : items) {
            if (!repo.spaceExists(it.spaceType(), it.spaceId())) {
                skipped.add(it.spaceType() + ":" + it.spaceId());
                continue;
            }
            repo.upsertSpaceExt(it.spaceType(), it.spaceId(), it.value());
            saved++;
        }
        return ApiResponse.ok(new BulkResult(saved, skipped));
    }

    @Operation(summary = "99.06 공간 보완 정보 삭제", description = "보완 정보를 지운다 (원본 공간은 그대로)")
    @AdminKeyHeader
    @DeleteMapping("/space-ext/{type}/{id}")
    public ApiResponse<Void> deleteSpaceExt(
            @Parameter(description = "공간 유형", example = "SEAT") @PathVariable SpaceType type,
            @Parameter(description = "공간 ID", example = "2463") @PathVariable long id) {
        if (repo.deleteSpaceExt(type, id) == 0) {
            throw new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "보완 정보가 없습니다: " + type + ":" + id);
        }
        return ApiResponse.ok();
    }

    @Operation(summary = "99.07 코드 조회", description = "코드표 전체 (00.04 와 같음)")
    @AdminKeyHeader
    @GetMapping("/codes")
    public ApiResponse<List<CodeResponse>> codes() {
        return ApiResponse.ok(common.findCodes(null));
    }

    @Operation(summary = "99.08 코드 표시명 저장", description = "오토에버 코드 의미가 확인되면 표시명을 등록한다 (예 SEAT_TYPE/BENCH → 벤치형). 없으면 추가")
    @AdminKeyHeader
    @PutMapping("/codes/{group}/{code}")
    public ApiResponse<Void> saveCode(
            @Parameter(description = "코드 그룹", example = "SEAT_TYPE") @PathVariable @Size(max = 30) String group,
            @Parameter(description = "코드", example = "BENCH") @PathVariable @Size(max = 30) String code,
            @Valid @RequestBody CodeRequest body) {
        repo.upsertCode(group.trim().toUpperCase(), code.trim(), body);
        return ApiResponse.ok();
    }
}
