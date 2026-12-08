package com.mpole.hana.hqsbuilding.sync;

import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.global.filter.AdminKeyHeader;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import com.mpole.hana.hqsbuilding.sync.dto.SyncLogResponse;
import com.mpole.hana.hqsbuilding.sync.dto.SyncRunResponse;
import com.mpole.hana.hqsbuilding.sync.job.*;
import com.mpole.hana.hqsbuilding.sync.repository.SyncLogRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 동기화 관리 — 수동 실행 · 로그 조회. {@code X-Admin-Key} 필요 (AdminKeyFilter).
 * 수동 실행은 {@code app.sync.enabled} 와 관계없이 동작한다 (개발 PC 에서 1회 확인용).
 */
@Tag(name = "99. 관리 — 동기화", description = "Partner 동기화 수동 실행 · 로그. 헤더 X-Admin-Key 필요 (Unity 클라이언트 미사용)")
@RestController
@RequestMapping("/api/v1/admin")
public class SyncAdminController {

    /**
     * 수동 실행 가능한 잡 묶음.
     * ALL = MASTER → USAGE → RESERVATION → CONGESTION 순서 (이용 집계가 좌석 마스터를 분모로 쓰므로 MASTER 먼저).
     * RETENTION(삭제)은 ALL 에 넣지 않는다.
     */
    public enum Job { ALL, MASTER, USAGE, RESERVATION, CONGESTION, RETENTION }

    private final MasterSyncJob master;
    private final UsageSnapshotJob usage;
    private final ReservationSyncJob reservation;
    private final CongestionSyncJob congestion;
    private final HousekeepingJob housekeeping;
    private final SyncLogRepository logs;

    public SyncAdminController(MasterSyncJob master, UsageSnapshotJob usage, ReservationSyncJob reservation,
                               CongestionSyncJob congestion, HousekeepingJob housekeeping, SyncLogRepository logs) {
        this.master = master;
        this.usage = usage;
        this.reservation = reservation;
        this.congestion = congestion;
        this.housekeeping = housekeeping;
        this.logs = logs;
    }

    @Operation(summary = "99.11 동기화 수동 실행",
            description = "ALL(= MASTER → USAGE → RESERVATION → CONGESTION 순서로 한 번에) · "
                    + "MASTER(층·좌석·회의실·사물함·시설·프로그램) · USAGE(이용 스냅샷) · RESERVATION · CONGESTION · RETENTION(보존기간 초과 삭제, ALL 미포함). "
                    + "완료까지 기다린 뒤 잡별 결과를 돌려준다. 앞 잡이 실패해도 다음 잡은 실행된다. 같은 잡이 실행 중이면 SKIP.")
    @AdminKeyHeader
    @PostMapping("/sync/{job}")
    public ApiResponse<List<SyncRunResponse>> run(@PathVariable Job job) {
        List<SyncRunResponse> result = switch (job) {
            case ALL -> {
                List<SyncRunResponse> all = new ArrayList<>(master.runAll(false));
                all.addAll(usage.runAll(false));
                all.add(reservation.run(false));
                all.add(congestion.run(false));
                yield all;
            }
            case MASTER -> master.runAll(false);
            case USAGE -> usage.runAll(false);
            case RESERVATION -> List.of(reservation.run(false));
            case CONGESTION -> List.of(congestion.run(false));
            case RETENTION -> List.of(housekeeping.retention(false));
        };
        return ApiResponse.ok(result);
    }

    @Operation(summary = "99.12 일별 집계 재계산", description = "지정 일(KST)의 tbl_usage_daily 를 다시 계산한다 (upsert).")
    @AdminKeyHeader
    @PostMapping("/aggregate")
    public ApiResponse<SyncRunResponse> aggregate(
            @Parameter(description = "집계일 yyyy-MM-dd", example = "2026-12-01")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(housekeeping.aggregate(date, false));
    }

    @Operation(summary = "99.13 동기화 로그 조회", description = "최근 순. job 을 비우면 전체 (예 USAGE_SEAT, MASTER_SEAT, CONGESTION)")
    @AdminKeyHeader
    @GetMapping("/sync-logs")
    public ApiResponse<List<SyncLogResponse>> syncLogs(
            @Parameter(description = "잡 이름 (선택)", example = "USAGE_SEAT") @RequestParam(required = false) String job,
            @Parameter(description = "건수 1~500", example = "50") @RequestParam(defaultValue = "50") int size) {
        if (size < 1 || size > 500) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, "size 는 1~500 입니다.");
        }
        return ApiResponse.ok(logs.findRecent(job == null || job.isBlank() ? null : job, size));
    }
}
