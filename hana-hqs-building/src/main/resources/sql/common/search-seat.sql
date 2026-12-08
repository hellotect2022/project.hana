-- 좌석 검색: 좌석명 또는 현재 이용 부서명
SELECT 'SEAT'              AS type,
       s.seat_id           AS id,
       s.seat_name         AS name,
       d.floor_code,
       d.display_name      AS floor_name,
       e.zone_name,
       e.usage_name,
       u.department_name,
       CASE u.seat_usage WHEN 'CHECKED_IN' THEN 'IN_USE' WHEN 'NOT_CHECKED_IN' THEN 'RESERVED' ELSE 'VACANT' END AS status,
       count(*) OVER ()    AS total_count
  FROM tbl_seat s
  JOIN tbl_floor_display d             ON d.partner_floor_id = s.floor_id
  LEFT JOIN tbl_space_ext e            ON e.space_type = 'SEAT' AND e.space_id = s.seat_id
  LEFT JOIN tbl_seat_usage_current u   ON u.seat_id = s.seat_id
 WHERE s.floor_id IN (:floorIds)
   AND s.deleted_at IS NULL AND s.is_view AND NOT COALESCE(e.hidden, false)
   AND (s.seat_name ILIKE :pattern ESCAPE '\' OR u.department_name ILIKE :pattern ESCAPE '\')
 ORDER BY d.sort_order, s.seat_name
 LIMIT :size OFFSET :offset
