-- 복지시설 검색: 시설명. 상태 = 오늘 운영시간 안이면 OPEN (weekday 1=월 … 7=일, ISO — 실측상 6·7 휴무)
SELECT 'FACILITY'          AS type,
       f.facility_id       AS id,
       f.facility_name     AS name,
       d.floor_code,
       d.display_name      AS floor_name,
       e.zone_name,
       e.usage_name,
       CAST(NULL AS varchar) AS department_name,
       CASE WHEN oh.operate_status AND CAST(:nowTime AS time) BETWEEN oh.start_time AND oh.end_time
            THEN 'OPEN' ELSE 'CLOSED' END AS status,
       count(*) OVER ()    AS total_count
  FROM tbl_facility f
  JOIN tbl_floor_display d                    ON d.partner_floor_id = f.floor_id
  LEFT JOIN tbl_space_ext e                   ON e.space_type = 'FACILITY' AND e.space_id = f.facility_id
  LEFT JOIN tbl_facility_operating_hour oh    ON oh.facility_id = f.facility_id AND oh.weekday = :isoDow
 WHERE f.floor_id IN (:floorIds)
   AND f.deleted_at IS NULL AND NOT COALESCE(e.hidden, false)
   AND f.facility_name ILIKE :pattern ESCAPE '\'
 ORDER BY d.sort_order, f.facility_name
 LIMIT :size OFFSET :offset
