-- 화면 층 매핑 전체 (숨김 포함) + 연결된 원본 층명
SELECT d.floor_code,
       d.display_name,
       d.partner_floor_id,
       f.floor_name      AS partner_floor_name,
       d.sort_order,
       d.visible,
       d.unity_floor_key,
       d.updated_at
  FROM tbl_floor_display d
  LEFT JOIN tbl_floor f ON f.floor_id = d.partner_floor_id
 ORDER BY d.sort_order
