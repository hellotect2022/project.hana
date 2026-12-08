package com.mpole.hana.hqsbuilding.sync;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 동기화 시각 계산 (KST 기준). 테스트에서 고정 Clock 을 넣을 수 있게 분리.
 */
@Component
public class SyncClock {

    private final ZoneId zone;
    private final Clock clock;

    @Autowired
    public SyncClock(@Value("${app.zone:Asia/Seoul}") String zone) {
        this(ZoneId.of(zone), Clock.systemUTC());
    }

    public SyncClock(ZoneId zone, Clock clock) {
        this.zone = zone;
        this.clock = clock;
    }

    public ZoneId zone() {
        return zone;
    }

    public OffsetDateTime now() {
        return ZonedDateTime.now(clock).withZoneSameInstant(zone).toOffsetDateTime();
    }

    public LocalDate today() {
        return now().toLocalDate();
    }

    /** 지금이 속한 N분 슬롯 시작 시각. 예) 13:37:42, 5분 → 13:35:00 */
    public OffsetDateTime slot(int intervalMinutes) {
        return slotOf(now(), intervalMinutes);
    }

    public static OffsetDateTime slotOf(OffsetDateTime t, int intervalMinutes) {
        OffsetDateTime m = t.truncatedTo(ChronoUnit.MINUTES);
        return m.minusMinutes(m.getMinute() % intervalMinutes);
    }

    /** 시간 버킷(정시) 시작. KST 는 정수 시간 오프셋이라 그대로 절삭해도 KST 정시다. */
    public static OffsetDateTime hourOf(OffsetDateTime t) {
        return t.truncatedTo(ChronoUnit.HOURS);
    }

    /** 날짜의 KST 특정 시각. */
    public OffsetDateTime at(LocalDate date, int hour) {
        return date.atStartOfDay(zone).plusHours(hour).toOffsetDateTime();
    }
}
