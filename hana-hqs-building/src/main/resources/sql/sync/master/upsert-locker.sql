INSERT INTO tbl_locker (locker_row_id, row_name, locker_group_id, locker_type_code, floor_id, enabled, src_upd_dtm, synced_at, deleted_at)
VALUES (:lockerRowId, :rowName, :lockerGroupId, :lockerTypeCode, :floorId, :enabled, :srcUpdDtm, :syncedAt, NULL)
ON CONFLICT (locker_row_id) DO UPDATE
   SET row_name         = EXCLUDED.row_name,
       locker_group_id  = EXCLUDED.locker_group_id,
       locker_type_code = EXCLUDED.locker_type_code,
       floor_id         = EXCLUDED.floor_id,
       enabled          = EXCLUDED.enabled,
       src_upd_dtm      = EXCLUDED.src_upd_dtm,
       synced_at        = EXCLUDED.synced_at,
       deleted_at       = NULL
