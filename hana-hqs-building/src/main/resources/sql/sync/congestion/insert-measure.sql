-- 측정 시각이 그대로면 중복 → 무시 (1분 수집이 같은 측정을 다시 받아도 1행)
INSERT INTO tbl_congestion_measure (post_id, measured_at, object_count, share_rate, status_name)
VALUES (:postId, :measuredAt, :objectCount, :shareRate, :statusName)
ON CONFLICT (post_id, measured_at) DO NOTHING
