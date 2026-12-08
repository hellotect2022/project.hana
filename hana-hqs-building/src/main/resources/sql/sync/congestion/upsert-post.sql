INSERT INTO tbl_congestion_post (post_id, post_name, floor_id, park_yn, synced_at, deleted_at)
VALUES (:postId, :postName, :floorId, :parkYn, :syncedAt, NULL)
ON CONFLICT (post_id) DO UPDATE
   SET post_name  = EXCLUDED.post_name,
       floor_id   = EXCLUDED.floor_id,
       park_yn    = EXCLUDED.park_yn,
       synced_at  = EXCLUDED.synced_at,
       deleted_at = NULL
