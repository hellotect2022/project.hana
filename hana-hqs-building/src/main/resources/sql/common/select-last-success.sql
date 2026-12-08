SELECT max(started_at)
  FROM tbl_sync_log
 WHERE job_name = :jobName
   AND status = 'SUCCESS'
