package com.mpole.hana.hqsbuilding.domain.common;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 해석된 조회 기간.
 *
 * @param from   시작일 (포함)
 * @param to     종료일 (포함)
 * @param fromTs from 00:00 KST
 * @param toTs   to 다음날 00:00 KST (제외)
 */
public record DateRange(LocalDate from, LocalDate to, OffsetDateTime fromTs, OffsetDateTime toTs) {

    public long days() {
        return to.toEpochDay() - from.toEpochDay() + 1;
    }
}
