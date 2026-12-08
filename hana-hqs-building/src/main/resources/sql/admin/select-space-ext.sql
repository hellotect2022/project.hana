-- 등록된 공간 보완 정보 + 공간 이름 (spaceType 이 NULL 이면 전체)
SELECT x.space_type,
       x.space_id,
       COALESCE(s.seat_name, r.room_name, g.locker_group_name, f.facility_name, p.post_name) AS space_name,
       x.zone_name,
       x.usage_name,
       x.building_name,
       x.capacity,
       x.grid_cols,
       x.unity_object_key,
       x.hidden,
       x.memo,
       x.updated_at
  FROM tbl_space_ext x
  LEFT JOIN tbl_seat s             ON x.space_type = 'SEAT'            AND s.seat_id = x.space_id
  LEFT JOIN tbl_room r             ON x.space_type = 'ROOM'            AND r.room_id = x.space_id
  LEFT JOIN tbl_locker_group g     ON x.space_type = 'LOCKER_GROUP'    AND g.locker_group_id = x.space_id
  LEFT JOIN tbl_facility f         ON x.space_type = 'FACILITY'        AND f.facility_id = x.space_id
  LEFT JOIN tbl_congestion_post p  ON x.space_type = 'CONGESTION_POST' AND p.post_id = x.space_id
 WHERE CAST(:spaceType AS varchar) IS NULL OR x.space_type = CAST(:spaceType AS varchar)
 ORDER BY x.space_type, x.space_id
