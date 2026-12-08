package com.mpole.hana.hqsbuilding.global.exception;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class CommonErrorCodeTest {

    @Test
    void 번호는_중복되지_않고_공통_대역_안에_있다() {
        var nos = Arrays.stream(CommonErrorCode.values()).map(CommonErrorCode::no).toList();
        assertThat(nos).doesNotHaveDuplicates();
        assertThat(nos).allMatch(n -> n >= 1000 && n <= 1999);
    }
}
