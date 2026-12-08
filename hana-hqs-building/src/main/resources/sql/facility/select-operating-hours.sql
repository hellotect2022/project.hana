SELECT weekday, operate_status, start_time, end_time
  FROM tbl_facility_operating_hour
 WHERE facility_id = :facilityId
 ORDER BY weekday
