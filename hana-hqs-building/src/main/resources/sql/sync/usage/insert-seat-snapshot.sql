-- 같은 슬롯 재실행 시 처음 값 유지 (멱등)
INSERT INTO tbl_seat_usage_snapshot (snapshot_at, seat_id, usage_id, seat_usage, floor_id, department_id)
VALUES (:slot, :seatId, :usageId, :seatUsage, :floorId, :departmentId)
ON CONFLICT (seat_id, snapshot_at) DO NOTHING
