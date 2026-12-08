INSERT INTO tbl_floor (floor_id, floor_name, srt_seq, use_yn, src_upd_dtm, synced_at, deleted_at)
VALUES (:floorId, :floorName, :srtSeq, :useYn, :srcUpdDtm, :syncedAt, NULL)
ON CONFLICT (floor_id) DO UPDATE
   SET floor_name  = EXCLUDED.floor_name,
       srt_seq     = EXCLUDED.srt_seq,
       use_yn      = EXCLUDED.use_yn,
       src_upd_dtm = EXCLUDED.src_upd_dtm,
       synced_at   = EXCLUDED.synced_at,
       deleted_at  = NULL
