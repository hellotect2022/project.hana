-- 그룹 안 칸 목록 (이름 = {그룹명}-{4자리 번호} 이므로 이름순 = 번호순)
SELECT l.locker_row_id                                AS locker_id,
       l.row_name,
       l.locker_type_code                             AS type_code,
       COALESCE(c.code_name, l.locker_type_code)      AS type_name,
       l.enabled
  FROM tbl_locker l
  LEFT JOIN tbl_code c  ON c.code_group = 'LOCKER_TYPE' AND c.code = l.locker_type_code
 WHERE l.locker_group_id = :groupId
   AND l.deleted_at IS NULL
 ORDER BY l.row_name
