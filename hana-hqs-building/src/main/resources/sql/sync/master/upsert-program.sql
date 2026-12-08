INSERT INTO tbl_facility_program (program_id, facility_id, program_name, program_start_dtm, program_end_dtm,
                                  duration_max_persons, src_upd_dtm, synced_at, deleted_at)
VALUES (:programId, :facilityId, :programName, :programStartDtm, :programEndDtm,
        :durationMaxPersons, :srcUpdDtm, :syncedAt, NULL)
ON CONFLICT (program_id) DO UPDATE
   SET facility_id          = EXCLUDED.facility_id,
       program_name         = EXCLUDED.program_name,
       program_start_dtm    = EXCLUDED.program_start_dtm,
       program_end_dtm      = EXCLUDED.program_end_dtm,
       duration_max_persons = EXCLUDED.duration_max_persons,
       src_upd_dtm          = EXCLUDED.src_upd_dtm,
       synced_at            = EXCLUDED.synced_at,
       deleted_at           = NULL
