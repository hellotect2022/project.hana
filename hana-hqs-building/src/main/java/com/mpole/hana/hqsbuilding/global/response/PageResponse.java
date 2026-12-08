package com.mpole.hana.hqsbuilding.global.response;

import java.util.List;

/**
 * 목록 + 페이지 정보 (mpole API 표준 §6). {@code ApiResponse.ok(PageResponse.of(...))} 로 감싸 쓴다.
 *
 * <pre>
 * { "content": [...], "page": { "number": 0, "size": 20, "totalElements": 135, "totalPages": 7 } }
 * </pre>
 */
public record PageResponse<T>(List<T> content, PageInfo page) {

    public static <T> PageResponse<T> of(List<T> content, int number, int size, long totalElements) {
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PageResponse<>(content, new PageInfo(number, size, totalElements, totalPages));
    }

    public record PageInfo(int number, int size, long totalElements, int totalPages) {
    }
}
