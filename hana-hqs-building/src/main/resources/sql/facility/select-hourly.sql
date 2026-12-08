-- 시간대별 이용: 비취소 예약이 걸쳐 있는 시(KST)마다 1건 → 시별 합계 (서비스에서 일수로 나눠 일평균)
SELECT CAST(extract(hour FROM g) AS int) AS hour,
       count(*)                          AS active_count
  FROM tbl_facility_reservation r
  JOIN tbl_facility f             ON f.facility_id = r.facility_id
  LEFT JOIN tbl_space_ext e       ON e.space_type = 'FACILITY' AND e.space_id = f.facility_id
  CROSS JOIN LATERAL generate_series(
        date_trunc('hour', r.reservation_start_dtm AT TIME ZONE :zone),
        r.reservation_end_dtm AT TIME ZONE :zone,
        interval '1 hour') AS g
 WHERE r.reservation_status_code <> 'CANCL'
   AND r.reservation_start_dtm >= :fromTs
   AND r.reservation_start_dtm <  :toTs
   AND f.floor_id IN (:floorIds)
   AND f.deleted_at IS NULL AND NOT COALESCE(e.hidden, false)
 GROUP BY 1
 ORDER BY 1
