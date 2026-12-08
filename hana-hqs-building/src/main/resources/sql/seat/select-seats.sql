-- 좌석 목록 + 현재 상태 (3D 색칠). unity_object_key 가 없으면 좌석명을 키로 쓴다
SELECT s.seat_id,
       s.seat_name,
       s.seat_type_code                                   AS type_code,
       COALESCE(c.code_name, s.seat_type_code)            AS type_name,
       d.floor_code,
       d.display_name                                     AS floor_name,
       e.zone_name,
       e.usage_name,
       COALESCE(e.unity_object_key, s.seat_name)          AS unity_object_key,
       CASE u.seat_usage WHEN 'CHECKED_IN' THEN 'IN_USE' WHEN 'NOT_CHECKED_IN' THEN 'RESERVED' ELSE 'VACANT' END AS status,
       u.department_name
  FROM tbl_seat s
  JOIN tbl_floor_display d            ON d.partner_floor_id = s.floor_id
  LEFT JOIN tbl_space_ext e           ON e.space_type = 'SEAT' AND e.space_id = s.seat_id
  LEFT JOIN tbl_code c                ON c.code_group = 'SEAT_TYPE' AND c.code = s.seat_type_code
  LEFT JOIN tbl_seat_usage_current u  ON u.seat_id = s.seat_id
 WHERE s.floor_id IN (:floorIds)
   AND s.deleted_at IS NULL AND s.is_view AND NOT COALESCE(e.hidden, false)
 ORDER BY d.sort_order, s.seat_name
