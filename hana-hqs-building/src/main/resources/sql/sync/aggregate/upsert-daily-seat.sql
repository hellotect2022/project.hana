-- 좌석 일별 집계 (층별). 사용률은 운영시간대 [bizStart, bizEnd) 버킷만, 세션은 usage_date 기준
WITH h AS (
    SELECT floor_id,
           avg(total_avg)  AS t,
           avg(in_use_avg) AS u
      FROM tbl_usage_hourly
     WHERE space_type = 'SEAT'
       AND bucket_at >= :bizStart
       AND bucket_at <  :bizEnd
     GROUP BY floor_id
), s AS (
    SELECT floor_id,
           count(*)                                       AS n,
           avg(checked_in_snapshots * :intervalMinutes)   AS m
      FROM tbl_seat_usage_session
     WHERE usage_date = :usageDate
       AND checked_in_snapshots > 0
     GROUP BY floor_id
)
INSERT INTO tbl_usage_daily (space_type, floor_id, usage_date, total_avg, in_use_avg, usage_rate, session_count, avg_usage_minutes)
SELECT 'SEAT',
       COALESCE(h.floor_id, s.floor_id),
       :usageDate,
       round(COALESCE(h.t, 0), 2),
       round(COALESCE(h.u, 0), 2),
       CASE WHEN COALESCE(h.t, 0) > 0 THEN round(h.u / h.t * 100, 2) ELSE 0 END,
       COALESCE(s.n, 0),
       round(s.m, 2)
  FROM h
  FULL JOIN s ON s.floor_id = h.floor_id
ON CONFLICT (space_type, floor_id, usage_date) DO UPDATE
   SET total_avg         = EXCLUDED.total_avg,
       in_use_avg        = EXCLUDED.in_use_avg,
       usage_rate        = EXCLUDED.usage_rate,
       session_count     = EXCLUDED.session_count,
       avg_usage_minutes = EXCLUDED.avg_usage_minutes
