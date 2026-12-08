-- 지금 운영 기간에 걸친 프로그램 (종료 9999-12-31 = 상시)
SELECT program_id,
       program_name        AS name,
       program_start_dtm   AS start_at,
       program_end_dtm     AS end_at,
       duration_max_persons AS max_persons
  FROM tbl_facility_program
 WHERE facility_id = :facilityId
   AND (program_start_dtm IS NULL OR program_start_dtm <= :now)
   AND (program_end_dtm   IS NULL OR program_end_dtm   >= :now)
 ORDER BY program_start_dtm, program_name
 LIMIT 50
