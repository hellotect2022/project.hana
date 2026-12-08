-- 한 시간 버킷을 층별 스냅샷에서 다시 계산 (멱등 — 매 스냅샷마다 현재 버킷 갱신)
INSERT INTO tbl_usage_hourly (space_type, floor_id, bucket_at, sample_count, total_avg, in_use_avg, in_use_max, reserved_avg)
SELECT space_type,
       floor_id,
       :bucketAt,
       count(*),
       round(avg(total_count), 2),
       round(avg(in_use_count), 2),
       max(in_use_count),
       round(avg(reserved_count), 2)
  FROM tbl_usage_floor_snapshot
 WHERE space_type = :spaceType
   AND snapshot_at >= :bucketAt
   AND snapshot_at <  :bucketEnd
 GROUP BY space_type, floor_id
ON CONFLICT (space_type, floor_id, bucket_at) DO UPDATE
   SET sample_count = EXCLUDED.sample_count,
       total_avg    = EXCLUDED.total_avg,
       in_use_avg   = EXCLUDED.in_use_avg,
       in_use_max   = EXCLUDED.in_use_max,
       reserved_avg = EXCLUDED.reserved_avg
