-- 층별 좌석 집계 스냅샷. 분모 = 노출 대상 좌석 (삭제X · is_view · 숨김X)
-- 이용이 0건인 층도 행이 생긴다 (좌석 마스터 기준 GROUP BY)
INSERT INTO tbl_usage_floor_snapshot (space_type, floor_id, snapshot_at, total_count, in_use_count, reserved_count)
SELECT 'SEAT',
       s.floor_id,
       :slot,
       count(*),
       count(*) FILTER (WHERE u.seat_usage = 'CHECKED_IN'),
       count(*) FILTER (WHERE u.seat_usage = 'NOT_CHECKED_IN')
  FROM tbl_seat s
  LEFT JOIN tbl_space_ext e          ON e.space_type = 'SEAT' AND e.space_id = s.seat_id
  LEFT JOIN tbl_seat_usage_current u ON u.seat_id = s.seat_id
 WHERE s.deleted_at IS NULL
   AND s.is_view
   AND NOT COALESCE(e.hidden, false)
 GROUP BY s.floor_id
ON CONFLICT (space_type, floor_id, snapshot_at) DO UPDATE
   SET total_count    = EXCLUDED.total_count,
       in_use_count   = EXCLUDED.in_use_count,
       reserved_count = EXCLUDED.reserved_count
