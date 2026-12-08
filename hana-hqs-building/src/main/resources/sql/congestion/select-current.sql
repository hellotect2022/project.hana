-- 측정 지점별 최신 측정값
SELECT p.post_id,
       p.post_name,
       d.floor_code,
       d.display_name                               AS floor_name,
       p.park_yn,
       COALESCE(e.unity_object_key, p.post_name)    AS unity_object_key,
       m.object_count,
       m.share_rate,
       m.status_name,
       m.measured_at
  FROM tbl_congestion_post p
  JOIN tbl_floor_display d   ON d.partner_floor_id = p.floor_id
  LEFT JOIN tbl_space_ext e  ON e.space_type = 'CONGESTION_POST' AND e.space_id = p.post_id
  LEFT JOIN LATERAL (
        SELECT object_count, share_rate, status_name, measured_at
          FROM tbl_congestion_measure
         WHERE post_id = p.post_id
         ORDER BY measured_at DESC
         LIMIT 1) m ON true
 WHERE p.floor_id IN (:floorIds)
   AND p.deleted_at IS NULL AND NOT COALESCE(e.hidden, false)
 ORDER BY d.sort_order, p.post_id
