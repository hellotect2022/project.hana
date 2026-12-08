-- 기간 내 시작하는 예약을 시설별로 (예약 0건 시설도 포함)
-- 평균 이용시간(분) = 종료 - 시작 + 1분 (원본 종료가 :59 로 끝남)
SELECT f.facility_id,
       f.facility_name                                                                     AS name,
       count(r.reservation_id) FILTER (WHERE r.reservation_status_code <> 'CANCL')          AS reserved,
       count(r.reservation_id) FILTER (WHERE r.reservation_status_code = 'CANCL')           AS canceled,
       round(avg(extract(epoch FROM (r.reservation_end_dtm - r.reservation_start_dtm)) / 60 + 1)
             FILTER (WHERE r.reservation_status_code <> 'CANCL'), 1)                       AS avg_minutes
  FROM tbl_facility f
  JOIN tbl_floor_display d              ON d.partner_floor_id = f.floor_id
  LEFT JOIN tbl_space_ext e             ON e.space_type = 'FACILITY' AND e.space_id = f.facility_id
  LEFT JOIN tbl_facility_reservation r  ON r.facility_id = f.facility_id
                                       AND r.reservation_start_dtm >= :fromTs
                                       AND r.reservation_start_dtm <  :toTs
 WHERE f.floor_id IN (:floorIds)
   AND f.deleted_at IS NULL AND NOT COALESCE(e.hidden, false)
 GROUP BY f.facility_id, f.facility_name, d.sort_order
 ORDER BY d.sort_order, f.facility_id
