-- 기간 사용률 재료: 운영시간대 [bizStart, bizEnd) 시(KST) 버킷의 사용 수 합 / 전체 수 합
SELECT COALESCE(sum(in_use_avg), 0)  AS in_use_sum,
       COALESCE(sum(total_avg), 0)   AS total_sum
  FROM tbl_usage_hourly
 WHERE space_type = 'SEAT'
   AND floor_id IN (:floorIds)
   AND bucket_at >= :fromTs
   AND bucket_at <  :toTs
   AND extract(hour FROM bucket_at AT TIME ZONE :zone) >= :bizStart
   AND extract(hour FROM bucket_at AT TIME ZONE :zone) <  :bizEnd
