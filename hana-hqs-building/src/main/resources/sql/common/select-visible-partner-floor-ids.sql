-- 전층(ALL) = 화면에 보이는 층 중 원본 층이 연결된 것 전부
SELECT partner_floor_id
  FROM tbl_floor_display
 WHERE visible
   AND partner_floor_id IS NOT NULL
 ORDER BY sort_order
