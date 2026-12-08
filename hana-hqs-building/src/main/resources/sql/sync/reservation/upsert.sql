-- 예약 누적 upsert. 응답에서 빠진 예약은 지우지 않는다 (지난 예약이 빠지는 것은 정상)
INSERT INTO tbl_facility_reservation AS t (reservation_id, program_id, facility_id, floor_id, department_id, department_name,
                                           reservation_start_dtm, reservation_end_dtm, reservation_status_code,
                                           reserved_dtm, canceled_dtm, src_update_dtm, first_seen_at, last_seen_at)
VALUES (:reservationId, :programId, :facilityId, :floorId, :departmentId, :departmentName,
        :reservationStartDtm, :reservationEndDtm, :reservationStatusCode,
        :reservedDtm, :canceledDtm, :srcUpdateDtm, :seenAt, :seenAt)
ON CONFLICT (reservation_id) DO UPDATE
   SET program_id              = EXCLUDED.program_id,
       facility_id             = EXCLUDED.facility_id,
       floor_id                = EXCLUDED.floor_id,
       department_id           = EXCLUDED.department_id,
       department_name         = EXCLUDED.department_name,
       reservation_start_dtm   = EXCLUDED.reservation_start_dtm,
       reservation_end_dtm     = EXCLUDED.reservation_end_dtm,
       reservation_status_code = EXCLUDED.reservation_status_code,
       reserved_dtm            = EXCLUDED.reserved_dtm,
       canceled_dtm            = EXCLUDED.canceled_dtm,
       src_update_dtm          = EXCLUDED.src_update_dtm,
       last_seen_at            = EXCLUDED.last_seen_at
