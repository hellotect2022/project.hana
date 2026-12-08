-- 총 사용 수 · 평균 사용시간(분): 기간 내 이용일의 체크인된 이용 건
SELECT count(*)                                              AS usage_count,
       round(avg(checked_in_snapshots * :intervalMinutes), 1) AS avg_minutes
  FROM tbl_seat_usage_session
 WHERE floor_id IN (:floorIds)
   AND usage_date BETWEEN :fromDate AND :toDate
   AND checked_in_snapshots > 0
