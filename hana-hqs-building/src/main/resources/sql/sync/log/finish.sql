UPDATE tbl_sync_log
   SET ended_at       = :endedAt,
       status         = :status,
       fetched_count  = :fetchedCount,
       upserted_count = :upsertedCount,
       deleted_count  = :deletedCount,
       http_status    = :httpStatus,
       message        = :message
 WHERE sync_log_id = :syncLogId
