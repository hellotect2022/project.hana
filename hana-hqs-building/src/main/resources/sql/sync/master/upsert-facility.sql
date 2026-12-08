INSERT INTO tbl_facility (facility_id, facility_name, floor_id, src_upd_dtm, synced_at, deleted_at)
VALUES (:facilityId, :facilityName, :floorId, :srcUpdDtm, :syncedAt, NULL)
ON CONFLICT (facility_id) DO UPDATE
   SET facility_name = EXCLUDED.facility_name,
       floor_id      = EXCLUDED.floor_id,
       src_upd_dtm   = EXCLUDED.src_upd_dtm,
       synced_at     = EXCLUDED.synced_at,
       deleted_at    = NULL
