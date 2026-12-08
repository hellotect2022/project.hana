package com.mpole.hana.hqsbuilding.sync;

/**
 * 잡 1회 결과 — tbl_sync_log 에 기록된다.
 *
 * @param fetched  Partner 응답 건수
 * @param upserted 저장 건수
 * @param deleted  소프트 삭제 건수
 * @param message  경고 등 부가 메시지 (없으면 null)
 */
public record SyncResult(int fetched, int upserted, int deleted, String message) {

    public static SyncResult of(int fetched, int upserted) {
        return new SyncResult(fetched, upserted, 0, null);
    }
}
