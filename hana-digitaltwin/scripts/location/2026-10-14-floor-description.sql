-- ============================================================================
-- 2026-10-14  층 설명(description) 추가 — tbl_unity_loc_floor
--
-- ✅ 2026-10-14 운영자가 수동 실행 완료. 기록용으로 남긴다(멱등이라 다시 돌려도 무해).
--
-- 엔티티 UnityLocFloor.description 과 짝. 로케이션 정보 조회(GET /api/device/location-info)에서만 응답에 실린다.
-- 층 이름이 아니라 floor_num(실제 층수, 지하는 음수)으로 맞춘다 — 전달받은 표기(B1)와 DB 이름(B1F)이 달라서.
-- 옥외·PH1F·PH2F 는 전달 목록에 없어 비워 둔다.
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================

ALTER TABLE core.tbl_unity_loc_floor ADD COLUMN IF NOT EXISTS description varchar(500);

UPDATE core.tbl_unity_loc_floor f SET description = v.descr
  FROM (VALUES
    (15, '공용 공간'),
    (14, '하나금융지주'),
    (13, '하나카드'),
    (12, '하나카드'),
    (11, '하나생명,하나증권,하나펀드서비스,하나캐피탈'),
    (10, '하나저축은행,하나FNI,하나금융티아이'),
    ( 9, '공용공간-식당'),
    ( 8, '공용공간-식당'),
    ( 7, '스마트워크 센터'),
    ( 6, '하나은행'), ( 5, '하나은행'), ( 4, '하나은행'), ( 3, '하나은행'),
    ( 2, '공용 회의실'),
    ( 1, '로비'),
    (-1, '복지 및 편의시설'),
    (-2, '주차장'), (-3, '주차장'), (-4, '주차장'), (-5, '주차장'), (-6, '주차장'), (-7, '주차장')
  ) AS v(num, descr)
 WHERE f.floor_num = v.num;

-- 확인: 22행이 채워져야 함
SELECT floor_name, floor_num, description FROM core.tbl_unity_loc_floor ORDER BY sort_order;
