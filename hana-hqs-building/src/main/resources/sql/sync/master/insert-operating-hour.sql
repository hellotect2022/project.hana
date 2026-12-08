INSERT INTO tbl_facility_operating_hour (facility_id, weekday, operate_status, start_time, end_time)
VALUES (:facilityId, :weekday, :operateStatus, :startTime, :endTime)
ON CONFLICT (facility_id, weekday) DO UPDATE
   SET operate_status = EXCLUDED.operate_status,
       start_time     = EXCLUDED.start_time,
       end_time       = EXCLUDED.end_time
