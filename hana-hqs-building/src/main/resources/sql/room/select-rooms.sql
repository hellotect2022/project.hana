-- 회의실 목록. 정원 = 보완 데이터 우선, 원본 0 은 미입력으로 보고 null. 이용 상태는 미제공(UNKNOWN)
SELECT r.room_id,
       r.room_name,
       r.room_type_code                                   AS type_code,
       COALESCE(c.code_name, r.room_type_code)            AS type_name,
       COALESCE(e.capacity, NULLIF(r.room_capacity, 0))   AS capacity,
       d.floor_code,
       d.display_name                                     AS floor_name,
       e.zone_name,
       e.usage_name,
       COALESCE(e.unity_object_key, r.room_name)          AS unity_object_key,
       'UNKNOWN'                                          AS status
  FROM tbl_room r
  JOIN tbl_floor_display d   ON d.partner_floor_id = r.floor_id
  LEFT JOIN tbl_space_ext e  ON e.space_type = 'ROOM' AND e.space_id = r.room_id
  LEFT JOIN tbl_code c       ON c.code_group = 'ROOM_TYPE' AND c.code = r.room_type_code
 WHERE r.floor_id IN (:floorIds)
   AND r.deleted_at IS NULL AND r.is_view AND NOT COALESCE(e.hidden, false)
 ORDER BY d.sort_order, r.room_name
