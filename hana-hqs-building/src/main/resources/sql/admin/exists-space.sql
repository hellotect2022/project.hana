-- 보완 정보를 달 공간이 원본에 있는지 (삭제 표시된 것도 허용)
SELECT EXISTS (
    SELECT 1 FROM tbl_seat            WHERE :spaceType = 'SEAT'            AND seat_id = :spaceId
    UNION ALL
    SELECT 1 FROM tbl_room            WHERE :spaceType = 'ROOM'            AND room_id = :spaceId
    UNION ALL
    SELECT 1 FROM tbl_locker_group    WHERE :spaceType = 'LOCKER_GROUP'    AND locker_group_id = :spaceId
    UNION ALL
    SELECT 1 FROM tbl_facility        WHERE :spaceType = 'FACILITY'        AND facility_id = :spaceId
    UNION ALL
    SELECT 1 FROM tbl_congestion_post WHERE :spaceType = 'CONGESTION_POST' AND post_id = :spaceId
)
