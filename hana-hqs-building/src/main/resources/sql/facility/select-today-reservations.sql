-- 오늘(KST) 시작하는 예약 집계 — 팝업 '예약현황'
SELECT count(*) FILTER (WHERE reservation_status_code <> 'CANCL')                                AS reserved,
       count(*) FILTER (WHERE reservation_status_code = 'CANCL')                                 AS canceled,
       count(*) FILTER (WHERE reservation_status_code <> 'CANCL' AND reservation_start_dtm > :now) AS upcoming
  FROM tbl_facility_reservation
 WHERE facility_id = :facilityId
   AND reservation_start_dtm >= :dayStart
   AND reservation_start_dtm <  :dayEnd
