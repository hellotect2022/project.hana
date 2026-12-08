package com.mpole.hana.hqsbuilding.domain.facility;

import com.mpole.hana.hqsbuilding.domain.common.*;
import com.mpole.hana.hqsbuilding.domain.common.dto.SpaceSummary;
import com.mpole.hana.hqsbuilding.domain.facility.FacilityDto.*;
import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class FacilityService {

    private final FacilityRepository repo;
    private final FloorResolver floors;
    private final PeriodResolver periods;
    private final SyncClock clock;

    public FacilityService(FacilityRepository repo, FloorResolver floors, PeriodResolver periods, SyncClock clock) {
        this.repo = repo;
        this.floors = floors;
        this.periods = periods;
        this.clock = clock;
    }

    public List<FacilityItem> getFacilities(String floor) {
        FloorScope scope = floors.resolve(floor);
        if (scope.isEmpty()) {
            return List.of();
        }
        OffsetDateTime now = clock.now();
        return repo.findFacilities(scope.partnerFloorIds(), now, now.getDayOfWeek().getValue());
    }

    public FacilityDetail getFacility(long id) {
        OffsetDateTime now = clock.now();
        FacilityItem f = repo.findFacility(id, now, now.getDayOfWeek().getValue())
                .orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "시설이 없습니다: " + id));
        LocalDate today = now.toLocalDate();
        TodayReservations today0 = repo.todayReservations(id, now, clock.at(today, 0), clock.at(today.plusDays(1), 0));
        return new FacilityDetail(f, f.operating() ? "OPEN" : "CLOSED", repo.findOperatingHours(id), today0,
                repo.findActivePrograms(id, now));
    }

    public FacilitySummary getSummary(String floor) {
        List<FacilityItem> list = getFacilities(floor);
        int operating = (int) list.stream().filter(FacilityItem::operating).count();
        long current = list.stream().mapToLong(FacilityItem::currentCount).sum();
        return new FacilitySummary(list.size(), operating, list.size() - operating,
                SpaceSummary.rate(operating, list.size()), current);
    }

    public FacilityStats getStats(String floor, LocalDate from, LocalDate to) {
        DateRange range = periods.resolve(from, to);
        OffsetDateTime df = repo.dataFrom();
        LocalDate dataFrom = df == null ? null : df.atZoneSameInstant(clock.zone()).toLocalDate();
        FloorScope scope = floors.resolve(floor);
        if (scope.isEmpty()) {
            return new FacilityStats(range.from(), range.to(), List.of(), null, 0, hourly(Map.of(), 1), dataFrom);
        }
        List<ByFacilityRow> rows = repo.byFacility(scope.partnerFloorIds(), range);
        long total = rows.stream().mapToLong(ByFacilityRow::reserved).sum();
        List<FacilityShare> shares = rows.stream()
                .map(r -> new FacilityShare(r.facilityId(), r.name(), r.reserved(), SpaceSummary.rate(r.reserved(), total)))
                .toList();
        // 시설별 평균을 예약 수로 가중 평균
        double weighted = 0;
        for (ByFacilityRow r : rows) {
            if (r.avgMinutes() != null) {
                weighted += r.avgMinutes().doubleValue() * r.reserved();
            }
        }
        BigDecimal avg = total > 0 ? BigDecimal.valueOf(weighted / total).setScale(1, RoundingMode.HALF_UP) : null;

        Map<Integer, Long> byHour = repo.hourly(scope.partnerFloorIds(), range, clock.zone().getId()).stream()
                .collect(Collectors.toMap(HourlyRow::hour, HourlyRow::activeCount));
        return new FacilityStats(range.from(), range.to(), shares, avg, total, hourly(byHour, range.days()), dataFrom);
    }

    public List<ReservationStatus> getReservationStatus(String floor, LocalDate from, LocalDate to) {
        DateRange range = periods.resolve(from, to);   // 층이 비어도 기간은 먼저 검증
        FloorScope scope = floors.resolve(floor);
        if (scope.isEmpty()) {
            return List.of();
        }
        return repo.byFacility(scope.partnerFloorIds(), range).stream()
                .map(r -> new ReservationStatus(r.facilityId(), r.name(), r.reserved(), r.canceled()))
                .toList();
    }

    /** 0~23시 채우기, 일평균 */
    private static List<FacilityHourly> hourly(Map<Integer, Long> byHour, long days) {
        List<FacilityHourly> out = new ArrayList<>(24);
        for (int h = 0; h < 24; h++) {
            long c = byHour.getOrDefault(h, 0L);
            out.add(new FacilityHourly(h, BigDecimal.valueOf((double) c / Math.max(days, 1)).setScale(1, RoundingMode.HALF_UP)));
        }
        return out;
    }
}
