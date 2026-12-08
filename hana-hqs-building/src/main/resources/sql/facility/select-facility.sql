-- 시설 1개 (팝업) — select-facilities 와 같은 컬럼, 층 제한 없음
SELECT f.facility_id,
       f.facility_name                                      AS name,
       d.floor_code,
       d.display_name                                       AS floor_name,
       COALESCE(e.unity_object_key, f.facility_name)        AS unity_object_key,
       e.capacity,
       COALESCE(oh.operate_status AND CAST(:nowTime AS time) BETWEEN oh.start_time AND oh.end_time, false) AS operating,
       oh.start_time                                        AS today_start,
       oh.end_time                                          AS today_end,
       (SELECT count(*)
          FROM tbl_facility_reservation r
         WHERE r.facility_id = f.facility_id
           AND r.reservation_status_code <> 'CANCL'
           AND r.reservation_start_dtm <= :now
           AND r.reservation_end_dtm + interval '1 minute' > :now)  AS current_count
  FROM tbl_facility f
  LEFT JOIN tbl_floor_display d             ON d.partner_floor_id = f.floor_id
  LEFT JOIN tbl_space_ext e                 ON e.space_type = 'FACILITY' AND e.space_id = f.facility_id
  LEFT JOIN tbl_facility_operating_hour oh  ON oh.facility_id = f.facility_id AND oh.weekday = :isoDow
 WHERE f.facility_id = :facilityId
   AND f.deleted_at IS NULL
