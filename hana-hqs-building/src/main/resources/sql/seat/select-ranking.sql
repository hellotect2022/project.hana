-- 좌석 이용(예약) 순위: 기간 내 이용 건수 (체크인 여부 무관 — 예약·배정 건수). 0건 좌석도 포함(BOTTOM 용)
-- {order} 는 코드의 고정값 DESC/ASC 로만 치환된다 (외부 입력 아님)
SELECT s.seat_id,
       s.seat_name,
       d.floor_code,
       d.display_name          AS floor_name,
       e.zone_name,
       e.usage_name,
       e.building_name,
       count(ss.usage_id)      AS reservation_count
  FROM tbl_seat s
  JOIN tbl_floor_display d             ON d.partner_floor_id = s.floor_id
  LEFT JOIN tbl_space_ext e            ON e.space_type = 'SEAT' AND e.space_id = s.seat_id
  LEFT JOIN tbl_seat_usage_session ss  ON ss.seat_id = s.seat_id
                                      AND ss.usage_date BETWEEN :fromDate AND :toDate
 WHERE s.floor_id IN (:floorIds)
   AND s.deleted_at IS NULL AND s.is_view AND NOT COALESCE(e.hidden, false)
 GROUP BY s.seat_id, s.seat_name, d.floor_code, d.display_name, d.sort_order, e.zone_name, e.usage_name, e.building_name
 ORDER BY reservation_count {order}, d.sort_order, s.seat_name
 LIMIT :limit
