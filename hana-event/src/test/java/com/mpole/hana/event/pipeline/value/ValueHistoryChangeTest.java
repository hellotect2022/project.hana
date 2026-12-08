package com.mpole.hana.event.pipeline.value;

import com.mpole.hana.common.dto.DeviceBundle;
import com.mpole.hana.common.dto.XnPointData;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** 값 이력 CHANGE 판정 — historyMode=CHANGE 포인트의 값 변화 (2026-10-28) */
class ValueHistoryChangeTest {

    private static final OffsetDateTime T0 = OffsetDateTime.parse("2026-10-28T10:00:00+09:00");

    private static XnPointData pt(long pointId, String value) {
        return XnPointData.builder().pointId(pointId).tagName("t" + pointId).valueRaw(value).build();
    }

    private static DeviceBundle bundle(long deviceId, XnPointData... points) {
        return new DeviceBundle(deviceId, "DEV-" + deviceId, T0, List.of(points));
    }

    @Test
    void 처음_보는_값은_바뀜이_아니다() {
        Map<Long, String> last = new HashMap<>();
        assertThat(ValueHistoryService.detectChanges(List.of(bundle(1, pt(10, "0"))), Set.of(10L), last)).isEmpty();
        assertThat(last).containsEntry(10L, "0");
    }

    @Test
    void 값이_달라지면_그_장비만() {
        Map<Long, String> last = new HashMap<>(Map.of(10L, "0", 20L, "5"));
        Set<Long> changed = ValueHistoryService.detectChanges(
                List.of(bundle(1, pt(10, "1")), bundle(2, pt(20, "5"))), Set.of(10L, 20L), last);
        assertThat(changed).containsExactly(1L);
    }

    @Test
    void CHANGE_가_아닌_포인트는_보지_않는다() {
        Map<Long, String> last = new HashMap<>(Map.of(30L, "0"));
        assertThat(ValueHistoryService.detectChanges(List.of(bundle(1, pt(30, "9"))), Set.of(10L), last)).isEmpty();
        assertThat(last).containsEntry(30L, "0");
    }

    @Test
    void 같은_배치에서_갔다가_돌아와도_바뀜이다() {
        // 0 → 1 → 0: 마지막 값은 처음과 같지만 중간에 바뀌었다
        Map<Long, String> last = new HashMap<>(Map.of(10L, "0"));
        Set<Long> changed = ValueHistoryService.detectChanges(
                List.of(bundle(1, pt(10, "1")), bundle(1, pt(10, "0"))), Set.of(10L), last);
        assertThat(changed).containsExactly(1L);
    }

    @Test
    void null_값으로_바뀌는_것도_바뀜이다() {
        Map<Long, String> last = new HashMap<>(Map.of(10L, "1"));
        assertThat(ValueHistoryService.detectChanges(List.of(bundle(1, pt(10, null))), Set.of(10L), last))
                .containsExactly(1L);
    }
}
