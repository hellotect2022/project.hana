-- 회의실 검색: 회의실명. 이용 상태는 미제공(UNKNOWN) — 오토에버 이용정보 구조 미확인
SELECT 'ROOM'              AS type,
       r.room_id           AS id,
       r.room_name         AS name,
       d.floor_code,
       d.display_name      AS floor_name,
       e.zone_name,
       e.usage_name,
       CAST(NULL AS varchar) AS department_name,
       'UNKNOWN'           AS status,
       count(*) OVER ()    AS total_count
  FROM tbl_room r
  JOIN tbl_floor_display d   ON d.partner_floor_id = r.floor_id
  LEFT JOIN tbl_space_ext e  ON e.space_type = 'ROOM' AND e.space_id = r.room_id
 WHERE r.floor_id IN (:floorIds)
   AND r.deleted_at IS NULL AND r.is_view AND NOT COALESCE(e.hidden, false)
   AND r.room_name ILIKE :pattern ESCAPE '\'
 ORDER BY d.sort_order, r.room_name
 LIMIT :size OFFSET :offset
