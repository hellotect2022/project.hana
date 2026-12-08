package com.mpole.hana.hqsbuilding.domain.seat;

import com.mpole.hana.hqsbuilding.domain.common.*;
import com.mpole.hana.hqsbuilding.domain.common.dto.HourlyUsage;
import com.mpole.hana.hqsbuilding.domain.common.dto.SpaceSummary;
import com.mpole.hana.hqsbuilding.domain.common.dto.UsageStats;
import com.mpole.hana.hqsbuilding.domain.seat.SeatDto.*;
import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import com.mpole.hana.hqsbuilding.sync.SyncProperties;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class SeatService {

    static final String SPACE = "SEAT";
    static final String USAGE_JOB = "USAGE_SEAT";

    private final SeatRepository repo;
    private final StatsRepository stats;
    private final CommonRepository common;
    private final FloorResolver floors;
    private final PeriodResolver periods;
    private final SyncProperties props;
    private final SyncClock clock;

    public SeatService(SeatRepository repo, StatsRepository stats, CommonRepository common, FloorResolver floors,
                       PeriodResolver periods, SyncProperties props, SyncClock clock) {
        this.repo = repo;
        this.stats = stats;
        this.common = common;
        this.floors = floors;
        this.periods = periods;
        this.props = props;
        this.clock = clock;
    }

    public List<SeatItem> getSeats(String floor) {
        FloorScope scope = floors.resolve(floor);
        return scope.isEmpty() ? List.of() : repo.findSeats(scope.partnerFloorIds());
    }

    public SpaceSummary getSummary(String floor) {
        FloorScope scope = floors.resolve(floor);
        OffsetDateTime asOf = common.findLastSuccess(USAGE_JOB);
        if (scope.isEmpty()) {
            return SpaceSummary.of(0, 0, 0, true, asOf);
        }
        SummaryRow r = repo.summary(scope.partnerFloorIds());
        return SpaceSummary.of(r.total(), r.inUse(), r.reserved(), true, asOf);
    }

    public UsageStats getStats(String floor, LocalDate from, LocalDate to) {
        FloorScope scope = floors.resolve(floor);
        DateRange range = periods.resolve(from, to);
        OffsetDateTime dataFrom = stats.dataFrom(SPACE);
        LocalDate dataFromDate = dataFrom == null ? null : dataFrom.atZoneSameInstant(clock.zone()).toLocalDate();
        OffsetDateTime asOf = common.findLastSuccess(USAGE_JOB);
        if (scope.isEmpty()) {
            return new UsageStats(range.from(), range.to(), null, null, 0, HourlyUsage.empty24(), dataFromDate, true, asOf);
        }
        List<Integer> ids = scope.partnerFloorIds();
        String zone = clock.zone().getId();

        StatsRepository.RateRow rate = stats.rate(ids, range, zone, props.businessStartHour(), props.businessEndHour());
        BigDecimal usageRate = rate.totalSum().signum() > 0
                ? SpaceSummary.rate(rate.inUseSum().doubleValue(), rate.totalSum().doubleValue())
                : null;

        SessionRow s = repo.sessions(ids, range, props.usageIntervalMinutes());
        int samplesPerHour = Math.max(60 / props.usageIntervalMinutes(), 1);
        Map<Integer, HourlyUsage> byHour = stats.hourly(ids, range, zone, samplesPerHour).stream()
                .collect(Collectors.toMap(HourlyUsage::hour, Function.identity()));

        return new UsageStats(range.from(), range.to(), usageRate, s.avgMinutes(), s.usageCount(),
                HourlyUsage.fill24(byHour), dataFromDate, true, asOf);
    }

    public List<SeatRankItem> getRanking(String floor, LocalDate from, LocalDate to, RankOrder order, int limit) {
        if (limit < 1 || limit > 50) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, "limit 는 1~50 입니다.");
        }
        FloorScope scope = floors.resolve(floor);
        if (scope.isEmpty()) {
            return List.of();
        }
        DateRange range = periods.resolve(from, to);
        List<RankRow> rows = repo.ranking(scope.partnerFloorIds(), range, order == null ? RankOrder.TOP : order, limit);
        List<SeatRankItem> out = new ArrayList<>(rows.size());
        int rank = 1;
        for (RankRow r : rows) {
            out.add(new SeatRankItem(rank++, r.seatId(), r.seatName(), r.reservationCount(), r.floorCode(),
                    location(r.floorName(), r.buildingName(), r.zoneName(), r.usageName())));
        }
        return out;
    }

    /** "3F 본관 A구역 세미나실" — 있는 값만 이어 붙인다 */
    static String location(String... parts) {
        return Stream.of(parts).filter(p -> p != null && !p.isBlank()).collect(Collectors.joining(" "));
    }
}
