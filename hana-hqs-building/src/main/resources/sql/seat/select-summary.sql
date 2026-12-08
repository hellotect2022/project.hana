-- 좌석 운영 현황 (현재). 분모 = 노출 대상 좌석
SELECT count(*)                                                     AS total,
       count(*) FILTER (WHERE u.seat_usage = 'CHECKED_IN')          AS in_use,
       count(*) FILTER (WHERE u.seat_usage = 'NOT_CHECKED_IN')      AS reserved
  FROM tbl_seat s
  LEFT JOIN tbl_space_ext e           ON e.space_type = 'SEAT' AND e.space_id = s.seat_id
  LEFT JOIN tbl_seat_usage_current u  ON u.seat_id = s.seat_id
 WHERE s.floor_id IN (:floorIds)
   AND s.deleted_at IS NULL AND s.is_view AND NOT COALESCE(e.hidden, false)
