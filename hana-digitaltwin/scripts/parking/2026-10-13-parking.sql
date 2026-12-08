-- ============================================================================
-- 2026-10-13  주차 입차·출차 기록 — 주차 시스템(MSSQL DRPKDBV5) 프로시저 결과를 우리 PostgreSQL 에 적재
--
--   gateway ParkingSyncScheduler 가 5분마다(앞 실행이 끝난 뒤 5분)
--     EXEC UP_SearchInCarinfo  'yyyyMMdd'   → tbl_parking_in
--     EXEC UP_SearchoutCarinfo 'yyyyMMdd'   → tbl_parking_out
--   를 불러 주차일련번호(parking_seq) 기준으로 UPSERT 한다. 바뀐 행만 UPDATE 되므로 같은 날을 반복 적재해도 쓰기가 거의 없다.
--
--   · 주차일련번호는 입차 때 생기고 출차 결과에도 같은 번호로 온다 → 입차·출차를 같은 주차 건으로 묶는 키
--   · 입차 결과의 출차여부는 나중에 '출차' 로 바뀐다 → INSERT 만 하면 안 되고 UPDATE 가 필요
--   · 출차 결과의 날짜 인자는 출차일 기준(어제 입차·오늘 출차도 오늘 결과에 포함)
--
-- ⚠ 2026-10-13 갱신: 두 테이블은 digitaltwin JPA 엔티티(ParkingIn / ParkingOut, ddl-auto=update)가 기동 때 만든다.
--   이 스크립트는 digitaltwin 을 띄우기 전에 테이블이 먼저 필요할 때만 쓰는 수동 생성용이다(IF NOT EXISTS 라 같이 써도 무해).
--   아래 v_parking_session 뷰는 엔티티 ParkingSession(@Subselect, FULL OUTER JOIN)으로 대체됐다 — 만들지 않아도 된다.
--
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================

CREATE TABLE IF NOT EXISTS core.tbl_parking_in (
    parking_seq    varchar(30)  PRIMARY KEY,               -- 주차일련번호
    in_date        date         NOT NULL,                  -- 입차일자
    in_time        time         NOT NULL,                  -- 입차시각
    in_at          timestamptz  NOT NULL,                  -- 입차일자+시각(KST) — 조회·정렬용
    car_no         varchar(20),                            -- 차량번호
    card_no        varchar(30),                            -- 입차카드번호('0' = 카드 없음)
    device_name    varchar(50),                            -- 장비명(B2입구 등)
    in_type        varchar(20),                            -- 입차구분
    customer_type  varchar(20),                            -- 입차고객구분
    exit_status    varchar(10),                            -- 출차여부(나가면 '출차')
    car_kind       varchar(20),                            -- 차량종류
    collected_at   timestamptz  NOT NULL DEFAULT now(),    -- 처음 적재된 시각
    updated_at     timestamptz  NOT NULL DEFAULT now()     -- 마지막으로 값이 바뀐 시각
);

CREATE TABLE IF NOT EXISTS core.tbl_parking_out (
    parking_seq    varchar(30)  PRIMARY KEY,               -- 주차일련번호(입차와 같은 번호)
    out_date       date         NOT NULL,                  -- 출차일자
    out_time       time         NOT NULL,                  -- 출차시각
    out_at         timestamptz  NOT NULL,                  -- 출차일자+시각(KST)
    car_no         varchar(20),
    card_no        varchar(30),                            -- 출차카드번호
    device_name    varchar(50),                            -- 장비명(B2출구#1 등)
    out_type       varchar(20),                            -- 출차구분
    customer_type  varchar(20),                            -- 출차고객구분
    exit_status    varchar(10),                            -- 출차여부
    car_kind       varchar(20),
    collected_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_parking_in_at   ON core.tbl_parking_in  (in_at);
CREATE INDEX IF NOT EXISTS idx_parking_in_car  ON core.tbl_parking_in  (car_no);
CREATE INDEX IF NOT EXISTS idx_parking_out_at  ON core.tbl_parking_out (out_at);
CREATE INDEX IF NOT EXISTS idx_parking_out_car ON core.tbl_parking_out (car_no);

COMMENT ON TABLE core.tbl_parking_in  IS '주차 입차 기록(주차 MSSQL UP_SearchInCarinfo 적재, gateway 5분 주기). 2026-10-13';
COMMENT ON TABLE core.tbl_parking_out IS '주차 출차 기록(주차 MSSQL UP_SearchoutCarinfo 적재, gateway 5분 주기). 2026-10-13';

-- (대체됨) 입차·출차를 한 줄로 — 이제 엔티티 ParkingSession(@Subselect) 가 FULL OUTER JOIN 으로 같은 역할을 한다.
-- 이 LEFT JOIN 뷰는 출차만 있는 건을 빠뜨린다. DB 에서 직접 보고 싶을 때만 참고용으로 남긴다.
CREATE OR REPLACE VIEW core.v_parking_session AS
SELECT i.parking_seq,
       i.car_no,
       i.in_at,
       o.out_at,
       i.device_name   AS in_device,
       o.device_name   AS out_device,
       i.card_no       AS in_card_no,
       o.card_no       AS out_card_no,
       i.exit_status,
       o.out_at - i.in_at AS stay
  FROM core.tbl_parking_in i
  LEFT JOIN core.tbl_parking_out o ON o.parking_seq = i.parking_seq;

-- 확인
-- SELECT count(*), min(in_at), max(in_at) FROM core.tbl_parking_in;
-- SELECT * FROM core.v_parking_session ORDER BY in_at DESC LIMIT 20;
