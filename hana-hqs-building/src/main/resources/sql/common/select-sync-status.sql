-- 잡별 최근 상태 (최근 :since 이후 로그만)
SELECT job_name,
       max(started_at) FILTER (WHERE status = 'SUCCESS')   AS last_success_at,
       max(started_at)                                      AS last_run_at,
       (array_agg(status  ORDER BY started_at DESC))[1]     AS last_status,
       (array_agg(message ORDER BY started_at DESC))[1]     AS last_message
  FROM tbl_sync_log
 WHERE started_at >= :since
 GROUP BY job_name
 ORDER BY job_name
