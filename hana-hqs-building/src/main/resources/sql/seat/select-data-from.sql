-- 이용 데이터 수집 시작 시각 (공간 유형별)
SELECT min(bucket_at)
  FROM tbl_usage_hourly
 WHERE space_type = :spaceType
