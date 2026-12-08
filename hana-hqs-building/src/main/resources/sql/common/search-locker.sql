-- 사물함 검색: 칸 이름 또는 그룹명. 사용불가(enabled=false)만 DISABLED, 나머지 이용 상태는 UNKNOWN
SELECT 'LOCKER'            AS type,
       l.locker_row_id     AS id,
       l.row_name          AS name,
       d.floor_code,
       d.display_name      AS floor_name,
       e.zone_name,
       e.usage_name,
       CAST(NULL AS varchar) AS department_name,
       CASE WHEN l.enabled THEN 'UNKNOWN' ELSE 'DISABLED' END AS status,
       count(*) OVER ()    AS total_count
  FROM tbl_locker l
  JOIN tbl_locker_group g    ON g.locker_group_id = l.locker_group_id
  JOIN tbl_floor_display d   ON d.partner_floor_id = l.floor_id
  LEFT JOIN tbl_space_ext e  ON e.space_type = 'LOCKER_GROUP' AND e.space_id = l.locker_group_id
 WHERE l.floor_id IN (:floorIds)
   AND l.deleted_at IS NULL AND g.deleted_at IS NULL AND NOT COALESCE(e.hidden, false)
   AND (l.row_name ILIKE :pattern ESCAPE '\' OR g.locker_group_name ILIKE :pattern ESCAPE '\')
 ORDER BY d.sort_order, l.row_name
 LIMIT :size OFFSET :offset
