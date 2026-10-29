package com.mpole.hana.digitaltwin.dashboard.power.service;

import com.mpole.hana.common.dto.XnPointData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PowerDiagramTagValueMapTest {

    @Test
    void extractsTagFromPointKey() {
        assertEquals(
                "RA",
                PowerDiagramTagValueMap.tagFromPointKey(
                        "PS_MCC_MCC_PN-A-B2-F3_RA",
                        "PS_MCC_MCC_PN-A-B2-F3"));
    }

    @Test
    void buildsMapByTagNameAndPointKey() {
        Map<String, String> map = PowerDiagramTagValueMap.build(
                List.of(
                        XnPointData.builder()
                                .tagName("RA")
                                .pointkey("PS_MCC_MCC_PN-A-B2-F3_RA")
                                .valueRaw("221.6")
                                .build(),
                        XnPointData.builder()
                                .tagName("")
                                .pointkey("PS_MCC_MCC_PN-A-B2-F3_R-S")
                                .valueRaw("220.1")
                                .build()),
                "PS_MCC_MCC_PN-A-B2-F3");
        assertEquals("221.6", map.get("RA"));
        assertEquals("220.1", map.get("R-S"));
    }

    @Test
    void tagFromPointKeyNullWhenBlank() {
        assertNull(PowerDiagramTagValueMap.tagFromPointKey(null, "x"));
    }
}
