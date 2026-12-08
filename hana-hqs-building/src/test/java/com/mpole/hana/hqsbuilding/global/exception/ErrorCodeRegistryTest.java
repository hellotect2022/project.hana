package com.mpole.hana.hqsbuilding.global.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorCodeRegistryTest {

    /**
     * 공통 번호 1001 을 다시 쓴 코드. enum 이 아니라 record 로 둔다 —
     * enum 이면 레지스트리 스캔에 잡혀 다른 테스트의 시작이 실패한다.
     */
    record DupNoCode(String code) implements ErrorCode {
        static final DupNoCode SOMETHING = new DupNoCode("SOMETHING");

        public int no() { return 1001; }
        public HttpStatus status() { return HttpStatus.BAD_REQUEST; }
        public String message() { return "x"; }
    }

    @Test
    void 프로젝트의_ErrorCode_enum_을_자동으로_찾고_번호순으로_정렬한다() {
        var registry = new ErrorCodeRegistry();
        assertThat(registry.all()).contains(CommonErrorCode.values());
        assertThat(registry.all()).isSortedAccordingTo((a, b) -> Integer.compare(a.no(), b.no()));
    }

    @Test
    void 번호가_겹치면_시작_실패() {
        List<ErrorCode> codes = new ArrayList<>(List.of(CommonErrorCode.values()));
        codes.add(DupNoCode.SOMETHING);
        assertThatThrownBy(() -> new ErrorCodeRegistry(codes))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("에러 번호 중복: 1001");
    }
}
