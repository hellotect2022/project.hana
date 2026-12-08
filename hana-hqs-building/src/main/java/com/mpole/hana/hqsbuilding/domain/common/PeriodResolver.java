package com.mpole.hana.hqsbuilding.domain.common;

import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import com.mpole.hana.hqsbuilding.global.exception.CommonErrorCode;
import com.mpole.hana.hqsbuilding.sync.SyncClock;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * from~to(KST 날짜, 양끝 포함) → 조회 범위.
 * 화면의 금일·전일·최근 7일·30일 버튼은 클라이언트가 날짜로 바꿔 보낸다 (2026-12-02 period 파라미터 폐지).
 */
@Component
public class PeriodResolver {

    static final int MAX_DAYS = 366;

    private final SyncClock clock;

    public PeriodResolver(SyncClock clock) {
        this.clock = clock;
    }

    public DateRange resolve(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new BusinessException(CommonErrorCode.MISSING_PARAMETER, "from·to 가 필요합니다.");
        }
        if (from.isAfter(to)) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, "from 이 to 보다 늦습니다.");
        }
        if (to.toEpochDay() - from.toEpochDay() + 1 > MAX_DAYS) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, "조회 기간은 최대 " + MAX_DAYS + "일입니다.");
        }
        return new DateRange(from, to, clock.at(from, 0), clock.at(to.plusDays(1), 0));
    }
}
