# HQS 건물관리 서비스 — 2단계 설계 ① DB

- 작성일: 2026-12-02 · 상태: **설계(승인 대기)**
- 선행: [01-plan.md](01-plan.md) §7 결정 확정 (독립 프로젝트 · `hqs_building` · BASE 템플릿 · 5분 · 무인증)
- 대상 DB: 하나드림과 같은 PostgreSQL 인스턴스의 DB `hdt`에 **신규 스키마 `hqs_building`** 를 만든다. 접속정보 원본은 `05-08.hanadream_db/docs/db-connections.md`
- `core` 스키마는 읽지도 쓰지도 않는다(완전 분리)

---

## 1. 설계 원칙

1. **원본은 오토에버**: 마스터 테이블의 PK는 Partner ID(`seat_id` 등)를 그대로 쓴다. 우리가 만든 대체키는 두지 않는다.
2. **하드 FK 없음**: 원본에 고아 참조(층 목록에 없는 floorId)와 테스트 데이터가 있어서 FK를 걸면 동기화가 깨진다. 참조 무결성은 조회 SQL에서 처리한다.
3. **삭제는 소프트 삭제**: 전체 동기화 응답에서 빠진 행은 `deleted_at`을 채우고, 다시 나타나면 NULL로 되돌린다.
4. **우리가 관리하는 값은 별도 테이블**: 원본 테이블은 동기화할 때 덮어쓰므로, 보완 값(표시명·구역·3D 키·정원)은 `*_ext`·`tbl_code`에 따로 둔다.
5. **시간은 `timestamptz`**, 집계 버킷은 KST 기준으로 자른다.
6. **스키마 관리는 수동 SQL**(2026-12-02 결정: Flyway 미사용). `hana-hqs-building/db/00~03-*.sql`을 순서대로 DBA가 실행하고, 이후 변경은 `04-…sql`처럼 번호를 이어 붙인다. 모든 스크립트는 멱등이다.
7. TimescaleDB가 이미 `hdt`에 설치돼 있으므로(`core.tbl_device_value_history`) 이력 테이블은 하이퍼테이블로 만든다. 확장이 없는 환경에서는 일반 테이블과 보존 잡으로 대체한다(§6).

## 2. 테이블 전체 지도

| 분류 | 테이블 | 출처 | 건수 규모 |
|---|---|---|---|
| 마스터 | `tbl_floor` | API 1 | 22 |
| | `tbl_seat` | API 2.1 | ~3,000 |
| | `tbl_room` | API 3.1 | ~200 |
| | `tbl_locker_group` | API 4.1에서 파생 | ~46 |
| | `tbl_locker` | API 4.1 | ~2,900 |
| | `tbl_facility` / `tbl_facility_operating_hour` | API 5.1 | 6 / 42 |
| | `tbl_facility_program` | API 5.2 | ~180 (누적) |
| | `tbl_congestion_post` | API 6.1에서 파생 | 24 |
| 보완(우리 관리) | `tbl_floor_display` | 수동 + 초기 시드 | ~25 |
| | `tbl_space_ext` | 수동 | 필요한 만큼 |
| | `tbl_code` | 시드 + 수동 | ~30 |
| 현재 상태 | `tbl_seat_usage_current` | API 2.2 | 수십~수백 |
| | `tbl_room_usage_current` / `tbl_locker_usage_current` | API 3.2 / 4.2 | **구조 미정(R1·L1)** — 명세를 받은 뒤 V2로 추가 |
| 이력 | `tbl_seat_usage_snapshot` ⏱ | 5분 스냅샷 | 일 ~수만 |
| | `tbl_usage_floor_snapshot` ⏱ | 5분 스냅샷(층별 집계) | 일 ~1.5만 |
| | `tbl_seat_usage_session` | 스냅샷에서 파생 | 일 수백 |
| | `tbl_facility_reservation` | API 5.3 누적 | 일 수십 |
| | `tbl_congestion_measure` ⏱ | API 6.1 (1분) | 일 ~3.5만 |
| 집계 | `tbl_usage_hourly` / `tbl_usage_daily` | 집계 잡 | 영구 보존 |
| 운영 | `tbl_sync_log` | 모든 잡 | 일 ~2천 |
| | `tbl_raw_payload` | 구조 미정 API 원문 | 14일 보존 |

⏱ = TimescaleDB 하이퍼테이블

## 3. DDL 초안 (확정본: `hana-hqs-building/db/01-create-tables.sql` — 전 컬럼 COMMENT 포함, 테이블 22개)

```sql
CREATE SCHEMA IF NOT EXISTS hqs_building;
SET search_path TO hqs_building;

-- ───────── 공통 동기화 컬럼 (마스터) ─────────
-- src_upd_dtm : 원본 updDtm   synced_at : 마지막으로 응답에서 본 시각
-- deleted_at  : 전체 응답에서 빠진 시각 (다시 나타나면 NULL)

-- 1) 층
CREATE TABLE IF NOT EXISTS tbl_floor (
    floor_id     integer PRIMARY KEY,           -- Partner floorId
    floor_name   varchar(20)  NOT NULL,          -- 원본명 (예: B7, 11F)
    srt_seq      integer,
    use_yn       boolean      NOT NULL DEFAULT true,
    src_upd_dtm  timestamptz,
    synced_at    timestamptz  NOT NULL,
    deleted_at   timestamptz
);

-- 2) 좌석
CREATE TABLE IF NOT EXISTS tbl_seat (
    seat_id        bigint PRIMARY KEY,
    seat_name      varchar(50)  NOT NULL,
    seat_type_code varchar(20),
    floor_id       integer      NOT NULL,         -- 소프트 참조 (FK 없음)
    is_view        boolean      NOT NULL DEFAULT true,
    src_upd_dtm    timestamptz,
    synced_at      timestamptz  NOT NULL,
    deleted_at     timestamptz
);
CREATE INDEX IF NOT EXISTS ix_seat_floor ON tbl_seat (floor_id) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_seat_name  ON tbl_seat (seat_name);

-- 3) 회의실
CREATE TABLE IF NOT EXISTS tbl_room (
    room_id        bigint PRIMARY KEY,
    room_name      varchar(50)  NOT NULL,
    room_type_code varchar(20),
    room_capacity  integer,                       -- 0 = 미입력으로 간주 (조회 시 ext 정원 우선)
    floor_id       integer      NOT NULL,
    is_view        boolean      NOT NULL DEFAULT true,
    src_upd_dtm    timestamptz,
    synced_at      timestamptz  NOT NULL,
    deleted_at     timestamptz
);
CREATE INDEX IF NOT EXISTS ix_room_floor ON tbl_room (floor_id) WHERE deleted_at IS NULL;

-- 4) 사물함 그룹 (lockers 응답의 lockerGroupId/Name 에서 파생)
CREATE TABLE IF NOT EXISTS tbl_locker_group (
    locker_group_id   bigint PRIMARY KEY,
    locker_group_name varchar(50) NOT NULL,
    floor_id          integer     NOT NULL,
    synced_at         timestamptz NOT NULL,
    deleted_at        timestamptz
);

-- 5) 사물함 칸
CREATE TABLE IF NOT EXISTS tbl_locker (
    locker_row_id    bigint PRIMARY KEY,
    row_name         varchar(50) NOT NULL,        -- 예: 11C-L4-0009
    locker_group_id  bigint      NOT NULL,
    locker_type_code varchar(20),
    floor_id         integer     NOT NULL,
    enabled          boolean     NOT NULL DEFAULT true,
    src_upd_dtm      timestamptz,
    synced_at        timestamptz NOT NULL,
    deleted_at       timestamptz
);
CREATE INDEX IF NOT EXISTS ix_locker_group ON tbl_locker (locker_group_id) WHERE deleted_at IS NULL;

-- 6) 복지시설 + 운영시간
CREATE TABLE IF NOT EXISTS tbl_facility (
    facility_id   bigint PRIMARY KEY,
    facility_name varchar(100) NOT NULL,
    floor_id      integer      NOT NULL,
    src_upd_dtm   timestamptz,
    synced_at     timestamptz  NOT NULL,
    deleted_at    timestamptz
);
CREATE TABLE IF NOT EXISTS tbl_facility_operating_hour (
    facility_id    bigint   NOT NULL,
    weekday        smallint NOT NULL CHECK (weekday BETWEEN 1 AND 7),  -- 원본 값 그대로 (1=월? → C8 확인)
    operate_status boolean  NOT NULL,
    start_time     time,
    end_time       time,
    PRIMARY KEY (facility_id, weekday)
);

-- 7) 프로그램 (응답에서 빠져도 지우지 않음 — 과거 예약이 참조)
CREATE TABLE IF NOT EXISTS tbl_facility_program (
    program_id           bigint PRIMARY KEY,
    facility_id          bigint       NOT NULL,
    program_name         varchar(200) NOT NULL,
    program_start_dtm    timestamptz,
    program_end_dtm      timestamptz,            -- 9999-12-31 = 상시
    duration_max_persons integer,
    src_upd_dtm          timestamptz,
    synced_at            timestamptz  NOT NULL,
    deleted_at           timestamptz
);
CREATE INDEX IF NOT EXISTS ix_program_facility ON tbl_facility_program (facility_id);

-- 8) 혼잡도 측정 지점
CREATE TABLE IF NOT EXISTS tbl_congestion_post (
    post_id    bigint PRIMARY KEY,               -- congestionPostInfoId
    post_name  varchar(100) NOT NULL,
    floor_id   integer      NOT NULL,
    park_yn    boolean      NOT NULL DEFAULT false,
    synced_at  timestamptz  NOT NULL,
    deleted_at timestamptz
);

-- ───────── 보완 (우리 관리, 동기화가 건드리지 않음) ─────────

-- 9) 화면 층 목록 (PH·전층 포함, 화면 정렬·표시명의 기준)
CREATE TABLE IF NOT EXISTS tbl_floor_display (
    floor_code       varchar(10) PRIMARY KEY,     -- API 파라미터로 쓰는 키: ALL, PH2, PH1, 15F … B7F
    display_name     varchar(20) NOT NULL,        -- 화면 표기
    partner_floor_id integer UNIQUE,              -- tbl_floor.floor_id (PH·ALL 은 NULL)
    sort_order       integer     NOT NULL,
    visible          boolean     NOT NULL DEFAULT true,
    unity_floor_key  varchar(50),                 -- Unity 층 오브젝트 키 (C4)
    updated_at       timestamptz NOT NULL DEFAULT now()
);

-- 10) 공간 보완 정보 (좌석·회의실·사물함그룹·시설·혼잡도지점 공용)
CREATE TABLE IF NOT EXISTS tbl_space_ext (
    space_type       varchar(20) NOT NULL CHECK (space_type IN ('SEAT','ROOM','LOCKER_GROUP','FACILITY','CONGESTION_POST')),
    space_id         bigint      NOT NULL,
    zone_name        varchar(50),                 -- 구역 (C5) 예: A구역
    usage_name       varchar(50),                 -- 용도 예: 업무공간, 세미나실
    building_name    varchar(50),                 -- 동 예: 본관
    capacity         integer,                     -- 정원 보완 (W1, room capacity 0 보정)
    grid_cols        integer,                     -- 사물함 그룹 격자 열 수 (L3)
    unity_object_key varchar(100),                -- 3D 오브젝트 키 (C4) — 비우면 이름 규칙 사용
    hidden           boolean     NOT NULL DEFAULT false,  -- 테스트 데이터 등 화면 제외 (C6)
    memo             varchar(200),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (space_type, space_id)
);

-- 11) 코드표 (C8)
CREATE TABLE IF NOT EXISTS tbl_code (
    code_group varchar(30) NOT NULL,              -- SEAT_TYPE, ROOM_TYPE, LOCKER_TYPE, RESERVATION_STATUS, SEAT_USAGE
    code       varchar(30) NOT NULL,
    code_name  varchar(50) NOT NULL,              -- 모르면 code 그대로 시드
    sort_order integer     NOT NULL DEFAULT 0,
    PRIMARY KEY (code_group, code)
);

-- ───────── 현재 상태 ─────────

-- 12) 좌석 현재 이용 (매 스냅샷마다 트랜잭션 안에서 전체 교체)
CREATE TABLE IF NOT EXISTS tbl_seat_usage_current (
    seat_id         bigint PRIMARY KEY,           -- 좌석당 1행 (S2 중복 제거 후)
    usage_id        bigint      NOT NULL,
    seat_usage      varchar(20) NOT NULL,         -- CHECKED_IN / NOT_CHECKED_IN
    floor_id        integer     NOT NULL,
    department_id   varchar(20),
    department_name varchar(100),
    observed_at     timestamptz NOT NULL
);

-- ───────── 이력 ─────────

-- 13) 좌석 스냅샷 (원본 단위, 재계산·감사용 / 보존 90일)
CREATE TABLE IF NOT EXISTS tbl_seat_usage_snapshot (
    snapshot_at   timestamptz NOT NULL,           -- 5분 슬롯 시각 (KST 기준 절삭)
    seat_id       bigint      NOT NULL,
    usage_id      bigint      NOT NULL,
    seat_usage    varchar(20) NOT NULL,
    floor_id      integer     NOT NULL,
    department_id varchar(20),
    PRIMARY KEY (seat_id, snapshot_at)
);

-- 14) 층별 스냅샷 (통계의 기본 재료 / 보존 13개월)
CREATE TABLE IF NOT EXISTS tbl_usage_floor_snapshot (
    space_type     varchar(20) NOT NULL,          -- SEAT (ROOM·LOCKER 는 R1·L1 후)
    floor_id       integer     NOT NULL,
    snapshot_at    timestamptz NOT NULL,
    total_count    integer     NOT NULL,          -- 그 시점 노출 대상 수
    in_use_count   integer     NOT NULL,
    reserved_count integer     NOT NULL,
    PRIMARY KEY (space_type, floor_id, snapshot_at)
);

-- 15) 좌석 이용 세션 (usage_id 단위 — 평균 사용시간·총 사용 수·순위의 재료)
CREATE TABLE IF NOT EXISTS tbl_seat_usage_session (
    usage_id              bigint PRIMARY KEY,
    seat_id               bigint      NOT NULL,
    floor_id              integer     NOT NULL,
    department_id         varchar(20),
    department_name       varchar(100),
    usage_date            date        NOT NULL,   -- first_seen_at 의 KST 날짜
    first_seen_at         timestamptz NOT NULL,
    last_seen_at          timestamptz NOT NULL,
    first_checked_in_at   timestamptz,
    last_checked_in_at    timestamptz,
    checked_in_snapshots  integer     NOT NULL DEFAULT 0,  -- × 주기(분) = 근사 사용시간 (S3)
    last_status           varchar(20) NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_session_date ON tbl_seat_usage_session (usage_date, floor_id);
CREATE INDEX IF NOT EXISTS ix_session_seat ON tbl_seat_usage_session (seat_id, usage_date);

-- 16) 복지시설 예약 (누적 upsert — W2)
CREATE TABLE IF NOT EXISTS tbl_facility_reservation (
    reservation_id          bigint PRIMARY KEY,
    program_id              bigint      NOT NULL,
    facility_id             bigint      NOT NULL,
    floor_id                integer     NOT NULL,
    department_id           varchar(20),
    department_name         varchar(100),
    reservation_start_dtm   timestamptz NOT NULL,
    reservation_end_dtm     timestamptz NOT NULL,
    reservation_status_code varchar(10) NOT NULL, -- COMPL / PROGR / CANCL
    reserved_dtm            timestamptz,
    canceled_dtm            timestamptz,
    src_update_dtm          timestamptz,
    first_seen_at           timestamptz NOT NULL,
    last_seen_at            timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_resv_facility_start ON tbl_facility_reservation (facility_id, reservation_start_dtm);

-- 17) 혼잡도 측정 (보존 13개월)
CREATE TABLE IF NOT EXISTS tbl_congestion_measure (
    post_id        bigint      NOT NULL,
    measured_at    timestamptz NOT NULL,          -- measurementDateTime
    object_count   integer,
    share_rate     numeric(6,2),
    status_name    varchar(20),
    PRIMARY KEY (post_id, measured_at)
);

-- ───────── 집계 (영구 보존) ─────────

-- 18) 시간대별
CREATE TABLE IF NOT EXISTS tbl_usage_hourly (
    space_type     varchar(20) NOT NULL,          -- SEAT / ROOM / LOCKER / FACILITY
    floor_id       integer     NOT NULL,
    bucket_at      timestamptz NOT NULL,          -- KST 정시
    sample_count   integer     NOT NULL,          -- 들어간 스냅샷 수 (12 = 완전)
    total_avg      numeric(10,2) NOT NULL,
    in_use_avg     numeric(10,2) NOT NULL,
    in_use_max     integer     NOT NULL,
    reserved_avg   numeric(10,2) NOT NULL,
    PRIMARY KEY (space_type, floor_id, bucket_at)
);

-- 19) 일별
CREATE TABLE IF NOT EXISTS tbl_usage_daily (
    space_type         varchar(20) NOT NULL,
    floor_id           integer     NOT NULL,
    usage_date         date        NOT NULL,
    total_avg          numeric(10,2) NOT NULL,    -- 운영시간대 평균
    in_use_avg         numeric(10,2) NOT NULL,    -- 운영시간대 평균
    usage_rate         numeric(5,2)  NOT NULL,    -- in_use_avg / total_avg × 100
    session_count      integer     NOT NULL,      -- 총 사용 수
    avg_usage_minutes  numeric(8,2),              -- 평균 사용시간
    PRIMARY KEY (space_type, floor_id, usage_date)
);

-- ───────── 운영 ─────────

-- 20) 동기화 로그 (보존 90일)
CREATE TABLE IF NOT EXISTS tbl_sync_log (
    sync_log_id   bigserial PRIMARY KEY,
    job_name      varchar(40) NOT NULL,           -- MASTER_FLOOR, USAGE_SEAT, RESERVATION, CONGESTION, AGGREGATE …
    started_at    timestamptz NOT NULL,
    ended_at      timestamptz,
    status        varchar(10) NOT NULL,           -- RUNNING / SUCCESS / FAIL / SKIP
    fetched_count integer,
    upserted_count integer,
    deleted_count integer,
    http_status   integer,
    message       varchar(1000)
);
CREATE INDEX IF NOT EXISTS ix_sync_log_job ON tbl_sync_log (job_name, started_at DESC);

-- 21) 구조 미정 API 원문 보관 (rooms/usage, lockers/usage — 보존 14일)
CREATE TABLE IF NOT EXISTS tbl_raw_payload (
    raw_id      bigserial PRIMARY KEY,
    endpoint    varchar(100) NOT NULL,
    fetched_at  timestamptz  NOT NULL,
    item_count  integer,
    payload     jsonb        NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_raw_payload ON tbl_raw_payload (endpoint, fetched_at DESC);
```

하이퍼테이블은 `db/02-timescale.sql`로 분리한다. 확장이 없으면 스크립트가 아무것도 하지 않고 끝난다.

```sql
SELECT create_hypertable('hqs_building.tbl_seat_usage_snapshot',  'snapshot_at', chunk_time_interval => interval '7 days',  if_not_exists => true);
SELECT create_hypertable('hqs_building.tbl_usage_floor_snapshot', 'snapshot_at', chunk_time_interval => interval '30 days', if_not_exists => true);
SELECT create_hypertable('hqs_building.tbl_congestion_measure',   'measured_at', chunk_time_interval => interval '7 days',  if_not_exists => true);
```

## 4. 초기 시드 (`db/03-seed.sql`)

- `tbl_floor_display`: `ALL(전층)`, `PH2`, `PH1`, `15F`…`1F`, `B1F`…`B7F` (화면 순서). `partner_floor_id`는 floor_name에서 이름 규칙(`B7`→`B7F`)으로 연결한다. PH1·PH2는 `partner_floor_id = NULL`로 둔다. 데이터가 생기면 수동으로 연결한다.
- `tbl_code`: 실측 코드를 모두 넣고 이름이 확인되지 않은 것은 `code_name = code`로 둔다. 확인된 것은 `SEAT_USAGE`(CHECKED_IN=사용, NOT_CHECKED_IN=예약)와 `RESERVATION_STATUS`(CANCL=취소)뿐이다.
- `tbl_space_ext`: `seat_name = 'test'` 같은 테스트 좌석을 `hidden = true`로 둔다(동기화 후 1회 실행하는 별도 스크립트).

## 5. 핵심 계산 규칙 (조회 SQL의 근거)

| 지표 | 정의 |
|---|---|
| 노출 대상 | `deleted_at IS NULL` + 원본 노출 플래그(`is_view`/`enabled`) + `ext.hidden = false` + 층이 `tbl_floor_display`에 연결됨 |
| 현재 사용 | `seat_usage_current.seat_usage = 'CHECKED_IN'` (S1 기본안) |
| 현재 예약 | `NOT_CHECKED_IN` |
| 현재 사용률 | 사용 / 노출 대상 × 100 |
| 기간 사용률 | Σ`usage_hourly.in_use_avg` / Σ`total_avg` (**운영시간대 버킷만** — 기본 평일 08~19시, 설정값) |
| 총 사용 수 | 기간 안의 `usage_date`를 가진 세션 중 `checked_in_snapshots > 0`인 것의 수 |
| 평균 사용시간 | 그 세션들의 `checked_in_snapshots × 5분` 평균 (오차 ±5분) |
| 시간대 추이 | 기간 안의 `usage_hourly`를 **시(0~23)별로 평균**한 사용률. 전체 차트는 시 단위 24점이고 화면 라벨(00·04·…·24)은 Unity가 정한다 |
| 순위 TOP/BOTTOM | 기간 안의 세션 수로 정렬. BOTTOM에는 0회 좌석도 포함(노출 대상 LEFT JOIN) |
| S2 중복 | 같은 `usage_id`가 여러 행으로 오면 CHECKED_IN을 우선하고, 같은 seat_id에 여러 usage가 오면 CHECKED_IN → 큰 usage_id 순 |
| 전층(ALL) | 저장하지 않고 조회할 때 층별로 합산 |

## 6. 보존 정책

| 테이블 | 보존 | 방법 |
|---|---|---|
| `tbl_seat_usage_snapshot` | 90일 | Timescale `drop_chunks` (없으면 보존 잡 DELETE) |
| `tbl_usage_floor_snapshot`, `tbl_congestion_measure` | 13개월 | 같음 |
| `tbl_sync_log` | 90일 | 보존 잡 DELETE |
| `tbl_raw_payload` | 14일 | 보존 잡 DELETE |
| 세션·예약·집계·마스터 | 영구 | – |

보존 기간은 모두 `application.yml`에서 바꿀 수 있다.

## 7. 용량 추정 (1년)

좌석 스냅샷: 하루 사용 좌석 최대 3,000석 × 288슬롯 ≈ 86만 행/일. 90일 보존이면 약 7,800만 행이 상한이다.
실측(45석)으로는 1만 3천 행/일 수준이라 부담이 없다. 나머지 테이블은 모두 수백만 행 이하다.

## 8. 배포 순서와 롤백

1. **(승인 게이트)** DBA가 `db/00`(스키마, 소유자 mpole) → `01`(테이블) → `02`(timescale) → `03`(시드)을 실행한다. `core`는 건드리지 않는다. 서버는 DDL을 실행하지 않는다.
2. 롤백: `DROP SCHEMA hqs_building CASCADE` 하나로 원복된다. 다른 스키마에 영향이 없다. **실행하려면 별도 승인이 필요하다.**
3. 서버 DB 계정에는 `hdt` DB의 `CREATE` 권한이 필요하다. 없으면 DBA가 스키마를 미리 만들고 소유권을 넘겨줘야 한다. 장비 그룹 작업 때 권한 문제로 막힌 전례가 있으니 **먼저 확인**한다.
