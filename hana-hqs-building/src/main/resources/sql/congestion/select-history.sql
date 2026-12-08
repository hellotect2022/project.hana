SELECT measured_at, object_count, share_rate, status_name
  FROM tbl_congestion_measure
 WHERE post_id = :postId
   AND measured_at >= :fromTs
   AND measured_at <  :toTs
 ORDER BY measured_at
