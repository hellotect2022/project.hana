package com.mpole.hana.hqsbuilding.sync.job;

import com.mpole.hana.hqsbuilding.partner.dto.PartnerDto.SeatUsageItem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.mpole.hana.hqsbuilding.sync.repository.UsageRepository.CHECKED_IN;

/**
 * 좌석 이용정보 중복 정리 (Gap S2).
 *
 * <p>실측: 같은 usageId 가 CHECKED_IN · NOT_CHECKED_IN 두 행으로 동시에 내려오는 경우가 있다(9/45건).
 * 의미가 확인될 때까지(오토에버 문의 4번) 다음 규칙을 쓴다.
 * <ol>
 *   <li>usageId 기준 1행 — CHECKED_IN 이 하나라도 있으면 CHECKED_IN</li>
 *   <li>seatId 기준 1행 — CHECKED_IN 우선, 같으면 usageId 큰 쪽(최근 이용)</li>
 * </ol>
 * usageId·seatId 가 없는 행은 버린다.
 */
public final class SeatUsageDedup {

    private SeatUsageDedup() {
    }

    public record Result(List<SeatUsageItem> perUsage, List<SeatUsageItem> perSeat, int dropped) {
    }

    public static Result apply(List<SeatUsageItem> items) {
        Map<Long, SeatUsageItem> byUsage = new LinkedHashMap<>();
        int dropped = 0;
        for (SeatUsageItem it : items) {
            if (it.usageId() == null || it.seatId() == null) {
                dropped++;
                continue;
            }
            byUsage.merge(it.usageId(), it, (old, cur) -> isIn(old) ? old : (isIn(cur) ? cur : old));
        }
        Map<Long, SeatUsageItem> bySeat = new LinkedHashMap<>();
        for (SeatUsageItem it : byUsage.values()) {
            bySeat.merge(it.seatId(), it, SeatUsageDedup::preferForSeat);
        }
        return new Result(new ArrayList<>(byUsage.values()), new ArrayList<>(bySeat.values()), dropped);
    }

    private static SeatUsageItem preferForSeat(SeatUsageItem a, SeatUsageItem b) {
        if (isIn(a) != isIn(b)) {
            return isIn(a) ? a : b;
        }
        return Objects.compare(a.usageId(), b.usageId(), Long::compare) >= 0 ? a : b;
    }

    private static boolean isIn(SeatUsageItem it) {
        return CHECKED_IN.equals(it.seatUsage());
    }
}
