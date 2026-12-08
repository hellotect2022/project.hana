package com.mpole.hana.hqsbuilding.domain.common;

import java.util.List;

/**
 * 해석된 층 범위.
 *
 * @param floorCode       요청한 층 코드 (ALL·PH1·11F …)
 * @param partnerFloorIds 대상 Partner floor_id 목록. PH 처럼 연결된 원본 층이 없으면 빈 목록
 */
public record FloorScope(String floorCode, List<Integer> partnerFloorIds) {

    public boolean isEmpty() {
        return partnerFloorIds.isEmpty();
    }
}
