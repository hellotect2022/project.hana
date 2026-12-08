-- jobName 이 NULL 이면 전체. NULL 파라미터 타입 추론 오류 방지를 위해 CAST
SELECT sync_log_id, job_name, started_at, ended_at, status,
       fetched_count, upserted_count, deleted_count, http_status, message
  FROM tbl_sync_log
 WHERE CAST(:jobName AS varchar) IS NULL OR job_name = CAST(:jobName AS varchar)
 ORDER BY started_at DESC
 LIMIT :size
