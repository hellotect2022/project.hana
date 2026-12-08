-- 이번 동기화(syncedAt)에서 보지 못한 행 = 원본에서 빠진 행 → 소프트 삭제
-- {table} 은 코드의 고정 enum 값으로만 치환된다 (외부 입력 아님)
UPDATE {table}
   SET deleted_at = :deletedAt
 WHERE deleted_at IS NULL
   AND synced_at < :syncedAt
