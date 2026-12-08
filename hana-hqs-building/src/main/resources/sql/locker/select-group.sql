-- 사물함 그룹 1개 (팝업 헤더). grid_cols 미등록이면 3
SELECT g.locker_group_id                                   AS group_id,
       g.locker_group_name                                 AS group_name,
       d.floor_code,
       d.display_name                                      AS floor_name,
       COALESCE(e.unity_object_key, g.locker_group_name)   AS unity_object_key,
       COALESCE(e.grid_cols, 3)                            AS grid_cols
  FROM tbl_locker_group g
  LEFT JOIN tbl_floor_display d  ON d.partner_floor_id = g.floor_id
  LEFT JOIN tbl_space_ext e      ON e.space_type = 'LOCKER_GROUP' AND e.space_id = g.locker_group_id
 WHERE g.locker_group_id = :groupId
   AND g.deleted_at IS NULL
