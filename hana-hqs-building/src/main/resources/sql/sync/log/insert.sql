INSERT INTO tbl_sync_log (job_name, started_at, status)
VALUES (:jobName, :startedAt, :status)
RETURNING sync_log_id
