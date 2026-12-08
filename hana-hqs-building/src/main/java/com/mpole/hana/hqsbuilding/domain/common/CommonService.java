package com.mpole.hana.hqsbuilding.domain.common;

import com.mpole.hana.hqsbuilding.domain.common.dto.CommonDto.*;
import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.global.response.PageResponse;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import com.mpole.hana.hqsbuilding.sync.SyncProperties;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CommonService {

    /**
     * 서비스 상태 판정 기준 — 마지막 성공이 이 시간 안이면 OK.
     * 주기의 약 3배 (USAGE 5분 → 15분, CONGESTION 1분 → 5분, RESERVATION 10분 → 30분, MASTER 1일 → 26시간).
     */
    static final Map<String, Duration> THRESHOLDS = new LinkedHashMap<>();

    static {
        THRESHOLDS.put("USAGE_SEAT", Duration.ofMinutes(15));
        THRESHOLDS.put("CONGESTION", Duration.ofMinutes(5));
        THRESHOLDS.put("RESERVATION", Duration.ofMinutes(30));
        for (String m : List.of("MASTER_FLOOR", "MASTER_SEAT", "MASTER_ROOM", "MASTER_LOCKER", "MASTER_FACILITY", "MASTER_PROGRAM")) {
            THRESHOLDS.put(m, Duration.ofHours(26));
        }
    }

    private final CommonRepository repo;
    private final FloorResolver floors;
    private final SyncClock clock;
    private final SyncProperties syncProps;

    public CommonService(CommonRepository repo, FloorResolver floors, SyncClock clock, SyncProperties syncProps) {
        this.repo = repo;
        this.floors = floors;
        this.clock = clock;
        this.syncProps = syncProps;
    }

    /** 화면 층 목록. 전층(ALL) 행의 수는 다른 층의 합 */
    public List<FloorResponse> getFloors() {
        List<FloorRow> rows = repo.findFloors();
        long seat = 0, room = 0, locker = 0, facility = 0;
        for (FloorRow r : rows) {
            if (r.partnerFloorId() != null) {
                seat += r.seatCount();
                room += r.roomCount();
                locker += r.lockerGroupCount();
                facility += r.facilityCount();
            }
        }
        List<FloorResponse> out = new ArrayList<>(rows.size());
        for (FloorRow r : rows) {
            boolean all = FloorResolver.ALL.equals(r.floorCode());
            out.add(new FloorResponse(r.floorCode(), r.displayName(), r.sortOrder(),
                    r.unityFloorKey() == null ? r.floorCode() : r.unityFloorKey(),
                    all ? seat : r.seatCount(), all ? room : r.roomCount(),
                    all ? locker : r.lockerGroupCount(), all ? facility : r.facilityCount()));
        }
        return out;
    }

    public ServiceStatus getStatus() {
        OffsetDateTime now = clock.now();
        Map<String, SyncStatusRow> byJob = new LinkedHashMap<>();
        for (SyncStatusRow r : repo.findSyncStatus(now.minusDays(3))) {
            byJob.put(r.jobName(), r);
        }
        List<JobStatus> jobs = new ArrayList<>();
        boolean anyDelayed = false;
        boolean anyData = !byJob.isEmpty();
        for (Map.Entry<String, Duration> t : THRESHOLDS.entrySet()) {
            SyncStatusRow r = byJob.remove(t.getKey());
            String status;
            if (r == null || r.lastSuccessAt() == null) {
                status = "NO_DATA";
                anyDelayed = true;
            } else if (r.lastSuccessAt().isBefore(now.minus(t.getValue()))) {
                status = "DELAYED";
                anyDelayed = true;
            } else {
                status = "OK";
            }
            jobs.add(new JobStatus(t.getKey(), status, (int) t.getValue().toMinutes(),
                    r == null ? null : r.lastSuccessAt(), r == null ? null : r.lastStatus(), r == null ? null : r.lastMessage()));
        }
        for (SyncStatusRow r : byJob.values()) {   // 판정 대상 아닌 잡 (RAW·집계·보존)
            jobs.add(new JobStatus(r.jobName(), "INFO", null, r.lastSuccessAt(), r.lastStatus(), r.lastMessage()));
        }
        String overall = !anyData ? "NO_DATA" : anyDelayed ? "DELAYED" : "OK";
        return new ServiceStatus(overall, syncProps.enabled(), now, jobs);
    }

    public List<CodeResponse> getCodes(String group) {
        return repo.findCodes(group == null || group.isBlank() ? null : group.trim().toUpperCase());
    }

    public PageResponse<SearchItem> search(SearchType type, String keyword, String floorCode, int page, int size) {
        if (type == null) {
            throw new BusinessException(CommonErrorCode.MISSING_PARAMETER, "type 이 필요합니다 (SEAT·ROOM·LOCKER·FACILITY).");
        }
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            throw new BusinessException(CommonErrorCode.MISSING_PARAMETER, "keyword 가 필요합니다.");
        }
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, "page ≥ 0, size 1~100 입니다.");
        }
        FloorScope scope = floors.resolve(floorCode);
        if (scope.isEmpty()) {
            return PageResponse.of(List.of(), page, size, 0);
        }
        OffsetDateTime now = clock.now();
        List<SearchRow> rows = repo.search(type, scope.partnerFloorIds(), "%" + escapeLike(kw) + "%", size, page * size,
                now.toLocalTime(), now.getDayOfWeek().getValue());
        long total = rows.isEmpty() ? 0 : rows.getFirst().totalCount();
        return PageResponse.of(rows.stream().map(SearchRow::toItem).toList(), page, size, total);
    }

    /** LIKE 특수문자(\ % _) 를 문자 그대로 검색 */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
