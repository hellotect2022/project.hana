-- 화면 층 목록 + 층별 공간 수 (노출 대상만). ALL·PH 처럼 원본 층이 없는 행은 0 → ALL 은 서비스에서 합산
SELECT d.floor_code,
       d.display_name,
       d.sort_order,
       d.unity_floor_key,
       d.partner_floor_id,
       (SELECT count(*)
          FROM tbl_seat s
          LEFT JOIN tbl_space_ext e ON e.space_type = 'SEAT' AND e.space_id = s.seat_id
         WHERE s.floor_id = d.partner_floor_id
           AND s.deleted_at IS NULL AND s.is_view AND NOT COALESCE(e.hidden, false))          AS seat_count,
       (SELECT count(*)
          FROM tbl_room r
          LEFT JOIN tbl_space_ext e ON e.space_type = 'ROOM' AND e.space_id = r.room_id
         WHERE r.floor_id = d.partner_floor_id
           AND r.deleted_at IS NULL AND r.is_view AND NOT COALESCE(e.hidden, false))          AS room_count,
       (SELECT count(*)
          FROM tbl_locker_group g
          LEFT JOIN tbl_space_ext e ON e.space_type = 'LOCKER_GROUP' AND e.space_id = g.locker_group_id
         WHERE g.floor_id = d.partner_floor_id
           AND g.deleted_at IS NULL AND NOT COALESCE(e.hidden, false))                         AS locker_group_count,
       (SELECT count(*)
          FROM tbl_facility f
          LEFT JOIN tbl_space_ext e ON e.space_type = 'FACILITY' AND e.space_id = f.facility_id
         WHERE f.floor_id = d.partner_floor_id
           AND f.deleted_at IS NULL AND NOT COALESCE(e.hidden, false))                         AS facility_count
  FROM tbl_floor_display d
 WHERE d.visible
 ORDER BY d.sort_order
