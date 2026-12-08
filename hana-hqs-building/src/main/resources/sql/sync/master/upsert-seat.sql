INSERT INTO tbl_seat (seat_id, seat_name, seat_type_code, floor_id, is_view, src_upd_dtm, synced_at, deleted_at)
VALUES (:seatId, :seatName, :seatTypeCode, :floorId, :isView, :srcUpdDtm, :syncedAt, NULL)
ON CONFLICT (seat_id) DO UPDATE
   SET seat_name      = EXCLUDED.seat_name,
       seat_type_code = EXCLUDED.seat_type_code,
       floor_id       = EXCLUDED.floor_id,
       is_view        = EXCLUDED.is_view,
       src_upd_dtm    = EXCLUDED.src_upd_dtm,
       synced_at      = EXCLUDED.synced_at,
       deleted_at     = NULL
