package com.mpole.hana.hqsbuilding.sync;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class SyncClockTest {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Test
    void 지금을_KST_5분_슬롯으로_자른다() {
        // 2026-12-02 04:37:42Z = 13:37:42 KST
        SyncClock c = new SyncClock(KST, Clock.fixed(Instant.parse("2026-12-02T04:37:42Z"), KST));

        OffsetDateTime slot = c.slot(5);

        assertThat(slot).isEqualTo(OffsetDateTime.parse("2026-12-02T13:35:00+09:00"));
        assertThat(SyncClock.hourOf(slot)).isEqualTo(OffsetDateTime.parse("2026-12-02T13:00:00+09:00"));
    }

    @Test
    void 자정_직후_슬롯의_날짜는_KST_기준() {
        // 2026-12-01 15:02Z = 2026-12-02 00:02 KST
        SyncClock c = new SyncClock(KST, Clock.fixed(Instant.parse("2026-12-01T15:02:10Z"), KST));

        assertThat(c.slot(5).toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(c.today()).isEqualTo(LocalDate.of(2026, 12, 2));
    }

    @Test
    void 운영시간_경계는_KST_정시() {
        SyncClock c = new SyncClock(KST, Clock.systemUTC());

        assertThat(c.at(LocalDate.of(2026, 12, 2), 8)).isEqualTo(OffsetDateTime.parse("2026-12-02T08:00:00+09:00"));
        assertThat(c.at(LocalDate.of(2026, 12, 2), 19)).isEqualTo(OffsetDateTime.parse("2026-12-02T19:00:00+09:00"));
    }
}
