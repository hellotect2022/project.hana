INSERT INTO tbl_locker_group (locker_group_id, locker_group_name, floor_id, synced_at, deleted_at)
VALUES (:lockerGroupId, :lockerGroupName, :floorId, :syncedAt, NULL)
ON CONFLICT (locker_group_id) DO UPDATE
   SET locker_group_name = EXCLUDED.locker_group_name,
       floor_id          = EXCLUDED.floor_id,
       synced_at         = EXCLUDED.synced_at,
       deleted_at        = NULL
