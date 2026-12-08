package com.mpole.hana.digitaltwin.external.hqs.wc.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** actionAt 패턴 고정 — 숫자만 온 값이 1970년(에포크 초)으로 읽히지 않는지 */
class HqsWcButtonActionRequestTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    private HqsWcButtonActionRequest read(String actionAtJson) throws Exception {
        return mapper.readValue("{\"deviceName\":\"BTN\",\"actionStatus\":\"진행완료\",\"actionAt\":" + actionAtJson + "}",
                HqsWcButtonActionRequest.class);
    }

    @Test
    void 오프셋_포함_정상() throws Exception {
        assertThat(read("\"2026-10-22T10:46:00+09:00\"").actionAt().toInstant())
                .isEqualTo(OffsetDateTime.parse("2026-10-22T10:46:00+09:00").toInstant());
    }

    @Test
    void 숫자만_오면_거부() {
        assertThatThrownBy(() -> read("\"2026\"")).isInstanceOf(InvalidFormatException.class);
    }

    @Test
    void 오프셋_없으면_거부() {
        assertThatThrownBy(() -> read("\"2026-10-22T10:46:00\"")).isInstanceOf(InvalidFormatException.class);
    }

    @Test
    void 없으면_null() throws Exception {
        assertThat(read("null").actionAt()).isNull();
    }
}
