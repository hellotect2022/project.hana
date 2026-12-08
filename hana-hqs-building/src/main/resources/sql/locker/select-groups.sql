-- 사물함 그룹 목록 + 칸 수 (이용 여부는 미제공 — 오토에버 이용정보 구조 미확인)
SELECT g.locker_group_id                                   AS group_id,
       g.locker_group_name                                 AS group_name,
       d.floor_code,
       d.display_name                                      AS floor_name,
       COALESCE(e.unity_object_key, g.locker_group_name)   AS unity_object_key,
       count(l.locker_row_id)                              AS total,
       count(l.locker_row_id) FILTER (WHERE l.enabled)     AS enabled_count
  FROM tbl_locker_group g
  JOIN tbl_floor_display d   ON d.partner_floor_id = g.floor_id
  LEFT JOIN tbl_space_ext e  ON e.space_type = 'LOCKER_GROUP' AND e.space_id = g.locker_group_id
  LEFT JOIN tbl_locker l     ON l.locker_group_id = g.locker_group_id AND l.deleted_at IS NULL
 WHERE g.floor_id IN (:floorIds)
   AND g.deleted_at IS NULL AND NOT COALESCE(e.hidden, false)
 GROUP BY g.locker_group_id, g.locker_group_name, d.floor_code, d.display_name, d.sort_order, e.unity_object_key
 ORDER BY d.sort_order, g.locker_group_name
