-- 응답에 포함된 시설의 운영시간을 지우고 다시 넣는다 (시설 단위 전체 교체)
DELETE FROM tbl_facility_operating_hour WHERE facility_id IN (:facilityIds)
