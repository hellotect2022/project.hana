package com.mpole.hana.digitaltwin.system.dto;

/**
 * @param droppedValueHistoryChunks 값 이력에서 버린 청크 수(하루 1개). -1 = 실패
 */
public record LogRetentionPurgeResponse(
        int deletedAccessRows,
        int deletedUsageRows,
        int accessRetentionDaysApplied,
        int usageRetentionDaysApplied,
        int droppedValueHistoryChunks,
        int valueHistoryRetentionDaysApplied
) {
}
