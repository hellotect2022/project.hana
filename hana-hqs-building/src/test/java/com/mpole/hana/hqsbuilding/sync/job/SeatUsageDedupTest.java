package com.mpole.hana.hqsbuilding.sync.job;

import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.SeatUsageItem;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class SeatUsageDedupTest {

    private static SeatUsageItem u(long usageId, long seatId, String status) {
        return new SeatUsageItem(usageId, seatId, "S" + seatId, 18, status, "D", "부서");
    }

    @Test
    void 같은_usageId_가_두_상태로_오면_CHECKED_IN_을_남긴다() {
        var r = SeatUsageDedup.apply(List.of(
                u(9195, 1667, "NOT_CHECKED_IN"),
                u(9195, 1667, "CHECKED_IN")));

        assertThat(r.perUsage()).singleElement().extracting(SeatUsageItem::seatUsage).isEqualTo("CHECKED_IN");
        assertThat(r.perSeat()).hasSize(1);
    }

    @Test
    void 한_좌석에_이용이_여럿이면_CHECKED_IN_다음_큰_usageId() {
        var r = SeatUsageDedup.apply(List.of(
                u(100, 1, "NOT_CHECKED_IN"),
                u(101, 1, "NOT_CHECKED_IN"),
                u(102, 2, "NOT_CHECKED_IN"),
                u(99, 2, "CHECKED_IN")));

        assertThat(r.perUsage()).hasSize(4);   // 세션은 usageId 마다 유지
        assertThat(r.perSeat()).extracting(SeatUsageItem::usageId).containsExactlyInAnyOrder(101L, 99L);
    }

    @Test
    void 식별자_없는_행은_버린다() {
        var r = SeatUsageDedup.apply(List.of(
                new SeatUsageItem(null, 1L, "x", 1, "CHECKED_IN", null, null),
                u(1, 2, "CHECKED_IN")));

        assertThat(r.dropped()).isEqualTo(1);
        assertThat(r.perSeat()).hasSize(1);
    }

    @Test
    void 실측_샘플_45건은_좌석_36석으로_정리된다() throws IOException {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        JsonNode items = mapper.readTree(new ClassPathResource("partner-samples/seats_usage.json").getInputStream())
                .path("data").path("items");
        List<SeatUsageItem> list = mapper.convertValue(items,
                mapper.getTypeFactory().constructCollectionType(List.class, SeatUsageItem.class));

        var r = SeatUsageDedup.apply(list);

        Set<Long> seats = list.stream().map(SeatUsageItem::seatId).collect(Collectors.toSet());
        assertThat(list).hasSize(45);
        assertThat(r.perSeat()).hasSize(seats.size());
        assertThat(r.perUsage().stream().map(SeatUsageItem::usageId).distinct().count()).isEqualTo(r.perUsage().size());
        // 9195 는 CHECKED_IN/NOT_CHECKED_IN 두 행 → CHECKED_IN
        assertThat(r.perUsage()).filteredOn(x -> x.usageId() == 9195L)
                .singleElement().extracting(SeatUsageItem::seatUsage).isEqualTo("CHECKED_IN");
    }
}
