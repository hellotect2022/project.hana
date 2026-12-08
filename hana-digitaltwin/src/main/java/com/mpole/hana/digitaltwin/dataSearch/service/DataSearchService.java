package com.mpole.hana.digitaltwin.dataSearch.service;

import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchAlarmEventRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchAlarmEventResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchDeviceRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchDeviceResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchHistoryRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchHistoryResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchSopEventRequest;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchSopEventResponse;
import com.mpole.hana.digitaltwin.dataSearch.dto.DataSearchSopTemplateResponse;
import com.mpole.hana.digitaltwin.dataSearch.repository.DataSearchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 데이터 검색 화면 (2026-11-30) — 관제분류(시스템) → 장비 목록 → 장비별 값 이력(태그별 행).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DataSearchService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DEVICE_DEFAULT_SIZE = 200;
    private static final int DEVICE_MAX_SIZE = 1000;
    private static final int HISTORY_DEFAULT_SIZE = 50;
    private static final int HISTORY_MAX_SIZE = 500;

    private final DataSearchRepository repository;

    /** 시스템(여러 개)에 매핑된 카테고리의 활성 장비 목록. 층·장비명 필터는 선택. */
    public Page<DataSearchDeviceResponse> getDevices(DataSearchDeviceRequest req) {
        List<Long> ids = req.systemIds() == null ? List.of()
                : req.systemIds().stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("systemIds 는 1개 이상 필요합니다.");
        }
        String kw = (req.keyword() == null || req.keyword().isBlank()) ? null : req.keyword().trim();
        PageRequest pageable = pageRequest(req.page(), req.size(), DEVICE_DEFAULT_SIZE, DEVICE_MAX_SIZE);

        long total = repository.countDevices(ids, req.floorId(), kw);
        List<DataSearchDeviceResponse> content = total == 0 ? List.of()
                : repository.findDevices(ids, req.floorId(), kw, pageable.getPageSize(), pageable.getOffset());
        return new PageImpl<>(content, pageable, total);
    }

    /**
     * 여러 장비의 기간 내 값 이력 — 스냅샷을 태그별 행으로 펼쳐 최신순 페이징.
     * <p>날짜 → KST 시각: from = 시작일 00:00, to = 종료일 다음 날 00:00(미만 조건) = 종료일 23:59:59.999… 까지.</p>
     */
    public Page<DataSearchHistoryResponse> getHistory(DataSearchHistoryRequest req) {
        if (req.from().isAfter(req.to())) {
            throw new IllegalArgumentException("from(시작일) 이 to(종료일) 보다 늦습니다.");
        }
        List<Long> ids = req.deviceIds().stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("deviceIds 는 1개 이상 필요합니다.");
        }
        OffsetDateTime fromAt = req.from().atStartOfDay(KST).toOffsetDateTime();
        OffsetDateTime toExclusive = req.to().plusDays(1).atStartOfDay(KST).toOffsetDateTime();
        PageRequest pageable = pageRequest(req.page(), req.size(), HISTORY_DEFAULT_SIZE, HISTORY_MAX_SIZE);

        long total = repository.countHistoryRows(ids, fromAt, toExclusive);
        List<DataSearchHistoryResponse> content = total == 0 ? List.of()
                : repository.findHistoryRows(ids, fromAt, toExclusive, pageable.getPageSize(), pageable.getOffset());
        return new PageImpl<>(content, pageable, total);
    }

    /**
     * 알람 이벤트(SOP·모의 제외) — 시스템타입·위치·검색어·완료 상태·기간(날짜) 필터, 발생 최신순 페이징.
     * <p>완료 = acked_at 존재(확인 = 종료, 기존 이벤트 이력 API 와 같은 기준).</p>
     */
    public Page<DataSearchAlarmEventResponse> getAlarmEvents(DataSearchAlarmEventRequest req) {
        if (req.from().isAfter(req.to())) {
            throw new IllegalArgumentException("from(시작일) 이 to(종료일) 보다 늦습니다.");
        }
        List<Long> systemIds = req.systemIds() == null ? List.of()
                : req.systemIds().stream().filter(Objects::nonNull).distinct().toList();
        String kw = (req.keyword() == null || req.keyword().isBlank()) ? null : req.keyword().trim();
        DataSearchRepository.AlarmEventFilter filter = new DataSearchRepository.AlarmEventFilter(
                systemIds, req.floorId(), kw, req.completed(),
                req.from().atStartOfDay(KST).toOffsetDateTime(),
                req.to().plusDays(1).atStartOfDay(KST).toOffsetDateTime());
        PageRequest pageable = pageRequest(req.page(), req.size(), HISTORY_DEFAULT_SIZE, HISTORY_MAX_SIZE);

        long total = repository.countAlarmEvents(filter);
        List<DataSearchAlarmEventResponse> content = total == 0 ? List.of()
                : repository.findAlarmEvents(filter, pageable.getPageSize(), pageable.getOffset());
        return new PageImpl<>(content, pageable, total);
    }

    /** SOP 상황 버튼 목록 — 활성 + STEP 있는 템플릿. */
    public List<DataSearchSopTemplateResponse> getSopTemplates() {
        return repository.findSopTemplates();
    }

    /**
     * SOP 이벤트(모의 포함) — SOP 상황·위치·검색어·완료 상태·기간(날짜) 필터, 발생 최신순 페이징.
     * <p>STEP 상태는 추정값(A안): 완료 이벤트 = 전부 DONE, 미완료 = 전부 PENDING. STEP 목록은 현재 템플릿 기준.</p>
     */
    public Page<DataSearchSopEventResponse> getSopEvents(DataSearchSopEventRequest req) {
        if (req.from().isAfter(req.to())) {
            throw new IllegalArgumentException("from(시작일) 이 to(종료일) 보다 늦습니다.");
        }
        List<Long> templateIds = req.templateIds() == null ? List.of()
                : req.templateIds().stream().filter(Objects::nonNull).distinct().toList();
        String kw = (req.keyword() == null || req.keyword().isBlank()) ? null : req.keyword().trim();
        DataSearchRepository.SopEventFilter filter = new DataSearchRepository.SopEventFilter(
                templateIds, req.floorId(), kw, req.completed(),
                req.from().atStartOfDay(KST).toOffsetDateTime(),
                req.to().plusDays(1).atStartOfDay(KST).toOffsetDateTime());
        PageRequest pageable = pageRequest(req.page(), req.size(), HISTORY_DEFAULT_SIZE, HISTORY_MAX_SIZE);

        long total = repository.countSopEvents(filter);
        if (total == 0) {
            return new PageImpl<>(List.of(), pageable, 0);
        }
        List<DataSearchRepository.SopEventRow> rows =
                repository.findSopEvents(filter, pageable.getPageSize(), pageable.getOffset());

        // 이 페이지에 나온 템플릿의 STEP 만 한 번에 조회
        List<Long> pageTemplateIds = rows.stream()
                .map(DataSearchRepository.SopEventRow::templateId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, List<DataSearchRepository.SopStepRow>> stepsByTemplate = pageTemplateIds.isEmpty() ? Map.of()
                : repository.findSopSteps(pageTemplateIds).stream()
                        .collect(Collectors.groupingBy(DataSearchRepository.SopStepRow::templateId));

        List<DataSearchSopEventResponse> content = rows.stream().map(r -> {
            boolean completed = r.ackedAt() != null;
            String estimated = completed ? "DONE" : "PENDING";
            // STEP 완료 시각(sop_result.steps[].completedAt, no 로 매칭)이 있으면 그 STEP 은 실제 DONE
            List<DataSearchSopEventResponse.Step> steps = r.templateId() == null ? List.of()
                    : stepsByTemplate.getOrDefault(r.templateId(), List.of()).stream()
                            .map(s -> {
                                OffsetDateTime at = r.stepCompletedAt().get(s.no());
                                return new DataSearchSopEventResponse.Step(
                                        s.no(), s.title(), at != null ? "DONE" : estimated, at);
                            })
                            .toList();
            return new DataSearchSopEventResponse(
                    r.eventId(), r.occurredAt(), r.templateId(), r.templateName(),
                    r.deviceId(), r.deviceName(), r.deviceDisplayName(),
                    r.floorName(), r.zoneName(), r.ruleName(),
                    r.simulated(), r.ackedAt(), completed, steps);
        }).toList();
        return new PageImpl<>(content, pageable, total);
    }

    private static PageRequest pageRequest(Integer page, Integer size, int defaultSize, int maxSize) {
        int p = (page == null || page < 0) ? 0 : page;
        int s = (size == null || size <= 0) ? defaultSize : Math.min(size, maxSize);
        return PageRequest.of(p, s);
    }
}
