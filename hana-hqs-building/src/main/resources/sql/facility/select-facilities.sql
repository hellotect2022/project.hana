-- 복지시설 목록 + 오늘 운영 상태 + 현재 이용(진행 중 비취소 예약 수)
-- weekday: 1=월 … 7=일 (ISO, 실측상 6·7 휴무로 판단). 종료시각은 :59 로 끝나므로 +1분까지 진행 중으로 본다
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
  JOIN tbl_floor_display d                  ON d.partner_floor_id = f.floor_id
  LEFT JOIN tbl_space_ext e                 ON e.space_type = 'FACILITY' AND e.space_id = f.facility_id
  LEFT JOIN tbl_facility_operating_hour oh  ON oh.facility_id = f.facility_id AND oh.weekday = :isoDow
 WHERE f.floor_id IN (:floorIds)
   AND f.deleted_at IS NULL AND NOT COALESCE(e.hidden, false)
 ORDER BY d.sort_order, f.facility_id
