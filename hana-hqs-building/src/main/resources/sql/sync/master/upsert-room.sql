INSERT INTO tbl_room (room_id, room_name, room_type_code, room_capacity, floor_id, is_view, src_upd_dtm, synced_at, deleted_at)
VALUES (:roomId, :roomName, :roomTypeCode, :roomCapacity, :floorId, :isView, :srcUpdDtm, :syncedAt, NULL)
ON CONFLICT (room_id) DO UPDATE
   SET room_name      = EXCLUDED.room_name,
       room_type_code = EXCLUDED.room_type_code,
       room_capacity  = EXCLUDED.room_capacity,
       floor_id       = EXCLUDED.floor_id,
       is_view        = EXCLUDED.is_view,
       src_upd_dtm    = EXCLUDED.src_upd_dtm,
       synced_at      = EXCLUDED.synced_at,
       deleted_at     = NULL
