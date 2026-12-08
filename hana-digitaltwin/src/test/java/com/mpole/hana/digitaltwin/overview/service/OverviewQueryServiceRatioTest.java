package com.mpole.hana.digitaltwin.overview.service;

import com.mpole.hana.digitaltwin.overview.dto.OverviewDtos.OverviewResponse;
import com.mpole.hana.digitaltwin.overview.dto.OverviewDtos.RatioCard;
import com.mpole.hana.digitaltwin.overview.entity.OverviewEnums.MemberType;
import com.mpole.hana.digitaltwin.overview.entity.OverviewEnums.Role;
import com.mpole.hana.digitaltwin.overview.entity.OverviewEnums.Section;
import com.mpole.hana.digitaltwin.overview.entity.OverviewEnums.ValueSource;
import com.mpole.hana.digitaltwin.overview.entity.OverviewItem;
import com.mpole.hana.digitaltwin.overview.entity.OverviewItemMember;
import com.mpole.hana.digitaltwin.overview.repository.OverviewItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 에너지 자립률(ENERGY_INDEPENDENCE, 카드 참조) 계산 — 2026-10-23 */
class OverviewQueryServiceRatioTest {

    private OverviewItemRepository repository;
    private OverviewLookup lookup;
    private OverviewItemService itemService;
    private OverviewQueryService service;
    private final Map<Long, OverviewLookup.CurrentValue> current = new HashMap<>();
    /** DB 에 있는 전체 항목(findAllById 응답용) */
    private final Map<Long, OverviewItem> db = new HashMap<>();

    @BeforeEach
    void setUp() {
        repository = mock(OverviewItemRepository.class);
        lookup = mock(OverviewLookup.class);
        itemService = mock(OverviewItemService.class);
        service = new OverviewQueryService(repository, itemService, lookup);
        when(lookup.currentValues(any())).thenReturn(current);
        when(lookup.infraInfo(any())).thenReturn(Map.of());
        when(repository.findAllById(any())).thenAnswer(inv -> {
            List<OverviewItem> out = new ArrayList<>();
            for (Object id : (Iterable<?>) inv.getArgument(0)) {
                if (db.containsKey(id)) out.add(db.get(id));
            }
            return out;
        });
    }

    private void value(long pointId, double v) {
        current.put(pointId, new OverviewLookup.CurrentValue(v, OffsetDateTime.now()));
    }

    /** 현재값 카드(포인트 1개) */
    private OverviewItem card(long id, Section section, String label, long pointId) {
        OverviewItemMember m = new OverviewItemMember();
        m.setMemberId(id * 100);
        m.setMemberType(MemberType.POINT);
        m.setPointId(pointId);
        OverviewItem it = new OverviewItem();
        it.setItemId(id);
        it.setSection(section);
        it.setLabel(label);
        it.setUnit("kWh");
        it.setValueSource(ValueSource.CURRENT_VALUE);
        it.setDecimals(1);
        it.replaceMembers(List.of(m));
        db.put(id, it);
        return it;
    }

    private static OverviewItemMember ref(long memberId, long refItemId, Role role, String expr) {
        OverviewItemMember m = new OverviewItemMember();
        m.setMemberId(memberId);
        m.setMemberType(MemberType.ITEM);
        m.setRefItemId(refItemId);
        m.setRole(role);
        m.setCoefficientExpr(expr);
        m.setCoefficient(Arrays.stream(expr.split("\\*")).map(BigDecimal::new).reduce(BigDecimal.ONE, BigDecimal::multiply));
        return m;
    }

    private OverviewItem ratio(long id, List<OverviewItemMember> members) {
        OverviewItem it = new OverviewItem();
        it.setItemId(id);
        it.setSection(Section.ENERGY_INDEPENDENCE);
        it.setLabel("자립률");
        it.setUnit("%");
        it.setDecimals(1);
        it.replaceMembers(members);
        db.put(id, it);
        return it;
    }

    @Test
    void 카드_값에_계수식을_곱해_분자_분모로_나눈다() {
        // 분자: 태양광 749.5×2.75 + 지열 62.0×1.162 = 2061.125 + 72.044 = 2133.169
        // 분모: 전력 3000×2.75 + 가스 100×10.5×1.1 = 8250 + 1155 = 9405 → 22.68…% → 22.7, 5등급
        value(1, 749.5);
        value(2, 62.0);
        value(3, 3000);
        value(4, 100);
        OverviewItem solar = card(1, Section.ENERGY_PRODUCTION, "태양광", 1);
        OverviewItem geo = card(2, Section.ENERGY_PRODUCTION, "지열", 2);
        OverviewItem power = card(3, Section.ENERGY_USAGE, "전력", 3);
        OverviewItem gas = card(4, Section.ENERGY_USAGE, "가스", 4);
        OverviewItem r = ratio(9, List.of(
                ref(91, 1, Role.NUMERATOR, "2.75"),
                ref(92, 2, Role.NUMERATOR, "1.162"),
                ref(93, 3, Role.DENOMINATOR, "2.75"),
                ref(94, 4, Role.DENOMINATOR, "10.5*1.1")));
        when(repository.findAllByActiveTrueOrderBySectionAscSortOrderAscItemIdAsc())
                .thenReturn(List.of(solar, geo, power, gas, r));

        OverviewResponse res = service.overview();
        RatioCard card = res.energyIndependence().get(0);

        assertThat(card.numerator()).isEqualByComparingTo("2133.169");
        assertThat(card.denominator()).isEqualByComparingTo("9405");
        assertThat(card.value()).isEqualByComparingTo("22.7");
        assertThat(card.grade()).isEqualTo(5);
        assertThat(card.missingCount()).isZero();
        assertThat(card.terms().get(3).factors()).containsExactly(new BigDecimal("10.5"), new BigDecimal("1.1"));
        assertThat(card.terms().get(3).coefficient()).isEqualByComparingTo("11.55");
        assertThat(card.terms().get(3).refLabel()).isEqualTo("가스");
        // 기존 카드는 그대로 나온다
        assertThat(res.energyProduction()).hasSize(2);
        assertThat(res.energyUsage()).hasSize(2);
    }

    @Test
    void 숨김_카드를_참조해도_계산하고_응답에는_숨김_카드를_내보내지_않는다() {
        value(1, 100);
        value(3, 200);
        OverviewItem solar = card(1, Section.ENERGY_PRODUCTION, "태양광", 1);
        card(3, Section.ENERGY_USAGE, "전력", 3); // 숨김 — 사용 중 목록에 없음
        OverviewItem r = ratio(9, List.of(
                ref(91, 1, Role.NUMERATOR, "1"),
                ref(93, 3, Role.DENOMINATOR, "1")));
        when(repository.findAllByActiveTrueOrderBySectionAscSortOrderAscItemIdAsc()).thenReturn(List.of(solar, r));

        OverviewResponse res = service.overview();

        assertThat(res.energyIndependence().get(0).value()).isEqualByComparingTo("50.0");
        assertThat(res.energyIndependence().get(0).grade()).isEqualTo(4);
        assertThat(res.energyUsage()).isEmpty();
    }

    @Test
    void 미리보기_1건도_참조_카드를_불러와_계산한다() {
        value(1, 120);
        value(3, 100);
        card(1, Section.ENERGY_PRODUCTION, "태양광", 1);
        card(3, Section.ENERGY_USAGE, "전력", 3);
        OverviewItem r = ratio(9, List.of(
                ref(91, 1, Role.NUMERATOR, "1"),
                ref(93, 3, Role.DENOMINATOR, "1")));
        when(itemService.find(9L)).thenReturn(r);

        RatioCard card = service.preview(9L).energyIndependence().get(0);

        assertThat(card.value()).isEqualByComparingTo("120.0");
        assertThat(card.grade()).isEqualTo(1);
    }

    @Test
    void 분모_카드_값이_없으면_null_이고_missing_으로_알린다() {
        value(1, 100); // 포인트 3 은 현재값 없음
        OverviewItem solar = card(1, Section.ENERGY_PRODUCTION, "태양광", 1);
        OverviewItem power = card(3, Section.ENERGY_USAGE, "전력", 3);
        OverviewItem r = ratio(9, List.of(
                ref(91, 1, Role.NUMERATOR, "1"),
                ref(93, 3, Role.DENOMINATOR, "1")));
        when(repository.findAllByActiveTrueOrderBySectionAscSortOrderAscItemIdAsc()).thenReturn(List.of(solar, power, r));

        RatioCard card = service.overview().energyIndependence().get(0);

        assertThat(card.value()).isNull();
        assertThat(card.grade()).isNull();
        assertThat(card.denominator()).isNull();
        assertThat(card.missingCount()).isEqualTo(1);
    }

    @Test
    void 지워진_카드를_참조하면_missing_표시() {
        value(1, 100);
        OverviewItem solar = card(1, Section.ENERGY_PRODUCTION, "태양광", 1);
        OverviewItem r = ratio(9, List.of(
                ref(91, 1, Role.NUMERATOR, "1"),
                ref(93, 77, Role.DENOMINATOR, "1"))); // 77 없음
        when(repository.findAllByActiveTrueOrderBySectionAscSortOrderAscItemIdAsc()).thenReturn(List.of(solar, r));

        RatioCard card = service.overview().energyIndependence().get(0);

        assertThat(card.value()).isNull();
        assertThat(card.terms().get(1).missing()).isTrue();
    }

    @Test
    void ZEB_등급_경계() {
        assertThat(OverviewQueryService.zebGrade(new BigDecimal("100"))).isEqualTo(1);
        assertThat(OverviewQueryService.zebGrade(new BigDecimal("99.9"))).isEqualTo(2);
        assertThat(OverviewQueryService.zebGrade(new BigDecimal("80"))).isEqualTo(2);
        assertThat(OverviewQueryService.zebGrade(new BigDecimal("60"))).isEqualTo(3);
        assertThat(OverviewQueryService.zebGrade(new BigDecimal("40"))).isEqualTo(4);
        assertThat(OverviewQueryService.zebGrade(new BigDecimal("20"))).isEqualTo(5);
        assertThat(OverviewQueryService.zebGrade(new BigDecimal("19.9"))).isNull();
        assertThat(OverviewQueryService.zebGrade(null)).isNull();
    }

    @Test
    void 계수식_해석() {
        assertThat(OverviewItemService.parseExpr("10.5*1.1", null))
                .containsExactly(new BigDecimal("10.5"), new BigDecimal("1.1"));
        assertThat(OverviewItemService.parseExpr(null, new BigDecimal("2.75"))).containsExactly(new BigDecimal("2.75"));
        assertThat(OverviewItemService.parseExpr("", null)).containsExactly(BigDecimal.ONE);
    }
}
