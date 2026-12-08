-- =====================================================================
-- hana-hqs-building 03 : 초기 시드 — ON CONFLICT DO NOTHING 으로 재실행 안전 (수정된 값은 덮어쓰지 않음)
--  - 화면 층 목록(tbl_floor_display): 화면 시안 순서. partner_floor_id 는 2026-12-02 실측 floors 응답 기준
--    (PH1·PH2 는 Partner 층 목록에 없음 → NULL, ALL = 전층 가상 층)
--  - 코드표(tbl_code): 실측된 코드 전부. 의미 미확인은 code_name = code (오토에버 문의 C8 후 갱신)
-- 이후 변경은 관리 API(/api/v1/admin/**) 로 한다.
-- =====================================================================

SET search_path TO hqs_building;

INSERT INTO tbl_floor_display (floor_code, display_name, partner_floor_id, sort_order) VALUES
    ('ALL', '전층', NULL,  0),
    ('PH2', 'PH2',  NULL,  1),
    ('PH1', 'PH1',  NULL,  2),
    ('15F', '15F',  16,    3),
    ('14F', '14F',  15,    4),
    ('13F', '13F',  14,    5),
    ('12F', '12F',  17,    6),
    ('11F', '11F',  18,    7),
    ('10F', '10F',  19,    8),
    ('9F',  '9F',   20,    9),
    ('8F',  '8F',   21,   10),
    ('7F',  '7F',   22,   11),
    ('6F',  '6F',   23,   12),
    ('5F',  '5F',   24,   13),
    ('4F',  '4F',   25,   14),
    ('3F',  '3F',   26,   15),
    ('2F',  '2F',   27,   16),
    ('1F',  '1F',   28,   17),
    ('B1F', 'B1F',  29,   18),
    ('B2F', 'B2F',  30,   19),
    ('B3F', 'B3F',  31,   20),
    ('B4F', 'B4F',  32,   21),
    ('B5F', 'B5F',  33,   22),
    ('B6F', 'B6F',  34,   23),
    ('B7F', 'B7F',  35,   24)
ON CONFLICT (floor_code) DO NOTHING;

INSERT INTO tbl_code (code_group, code, code_name, sort_order) VALUES
    ('SEAT_USAGE',         'CHECKED_IN',     '사용',   1),
    ('SEAT_USAGE',         'NOT_CHECKED_IN', '예약',   2),
    ('SEAT_TYPE',          'BENCH',  'BENCH',  1),
    ('SEAT_TYPE',          'NOL',    'NOL',    2),
    ('SEAT_TYPE',          'PIN',    'PIN',    3),
    ('SEAT_TYPE',          'TEAM',   'TEAM',   4),
    ('SEAT_TYPE',          'FOCUS',  'FOCUS',  5),
    ('SEAT_TYPE',          'CONR',   'CONR',   6),
    ('SEAT_TYPE',          'DUAL',   'DUAL',   7),
    ('ROOM_TYPE',          'NORML',  'NORML',  1),
    ('ROOM_TYPE',          'EXECU',  'EXECU',  2),
    ('ROOM_TYPE',          'SPECL',  'SPECL',  3),
    ('ROOM_TYPE',          'ETC',    'ETC',    4),
    ('LOCKER_TYPE',        'PERS',   'PERS',   1),
    ('LOCKER_TYPE',        'TEAM',   'TEAM',   2),
    ('RESERVATION_STATUS', 'PROGR',  'PROGR',  1),
    ('RESERVATION_STATUS', 'COMPL',  'COMPL',  2),
    ('RESERVATION_STATUS', 'CANCL',  '취소',   3)
ON CONFLICT (code_group, code) DO NOTHING;
