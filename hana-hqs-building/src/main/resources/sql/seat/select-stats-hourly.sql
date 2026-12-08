-- 시간대 추이: 버킷마다 대상 층 합산 → 같은 시(KST)끼리 기간 평균
WITH b AS (
    SELECT bucket_at,
           sum(in_use_avg)   AS u,
           sum(total_avg)    AS t,
           sum(in_use_max)   AS m,
           avg(sample_count) AS sc
      FROM tbl_usage_hourly
     WHERE space_type = 'SEAT'
       AND floor_id IN (:floorIds)
       AND bucket_at >= :fromTs
       AND bucket_at <  :toTs
     GROUP BY bucket_at
)
SELECT CAST(extract(hour FROM bucket_at AT TIME ZONE :zone) AS int)        AS hour,
       round(avg(CASE WHEN t > 0 THEN u / t * 100 END), 1)                 AS usage_rate,
       round(avg(u), 1)                                                     AS in_use_avg,
       CAST(max(m) AS int)                                                  AS in_use_max,
       CAST(round(least(avg(sc) / :samplesPerHour * 100, 100)) AS int)      AS sample_completeness
  FROM b
 GROUP BY 1
 ORDER BY 1
