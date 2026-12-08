-- usageId 단위 세션 누적.
-- 같은 슬롯을 다시 실행하면 WHERE (t.last_seen_at < 새 슬롯) 가 거짓 → 이중 집계 없음 (멱등)
INSERT INTO tbl_seat_usage_session AS t (usage_id, seat_id, floor_id, department_id, department_name, usage_date,
                                         first_seen_at, last_seen_at, first_checked_in_at, last_checked_in_at,
                                         checked_in_snapshots, last_status)
VALUES (:usageId, :seatId, :floorId, :departmentId, :departmentName, :usageDate,
        :slot, :slot, :checkedInAt, :checkedInAt,
        :checkedInIncrement, :seatUsage)
ON CONFLICT (usage_id) DO UPDATE
   SET last_seen_at         = EXCLUDED.last_seen_at,
       last_status          = EXCLUDED.last_status,
       department_id        = EXCLUDED.department_id,
       department_name      = EXCLUDED.department_name,
       first_checked_in_at  = COALESCE(t.first_checked_in_at, EXCLUDED.first_checked_in_at),
       last_checked_in_at   = COALESCE(EXCLUDED.last_checked_in_at, t.last_checked_in_at),
       checked_in_snapshots = t.checked_in_snapshots + EXCLUDED.checked_in_snapshots
 WHERE t.last_seen_at < EXCLUDED.last_seen_at
