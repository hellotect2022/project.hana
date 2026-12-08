-- =====================================================================
-- hana-hqs-building 01 : 테이블 생성 (hqs_building) — 수동 실행 (00 → 01 → 02 → 03 순서)
-- 설계: 05-02.hanadream/docs/integration/hqs-building/02-design-db.md
-- 실행 계정: 스키마 소유자(또는 CREATE 권한 보유자). 멱등(IF NOT EXISTS) — 재실행 안전
-- 테이블명에 스키마를 붙이지 않고 아래 search_path 로 hqs_building 에 만든다.
-- 원칙: 하드 FK 없음(원본에 고아 참조 존재) · 마스터는 소프트 삭제(deleted_at) · 시간은 timestamptz
-- 원본 필드명은 코멘트에 [Partner: 필드명] 으로 표기한다.
-- =====================================================================

SET search_path TO hqs_building;


-- ═════════════════════════════════════════════════════════════════════
-- 마스터 (원본 = 오토에버 Partner API, PK = Partner ID)
-- ═════════════════════════════════════════════════════════════════════

-- 1) 층 ─────────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_floor (
    floor_id     integer PRIMARY KEY,
    floor_name   varchar(20)  NOT NULL,
    srt_seq      integer,
    use_yn       boolean      NOT NULL DEFAULT true,
    src_upd_dtm  timestamptz,
    synced_at    timestamptz  NOT NULL,
    deleted_at   timestamptz
);
COMMENT ON TABLE  tbl_floor             IS '층 마스터 (Partner GET /hqs/floors). 화면 표기·정렬은 tbl_floor_display 기준';
COMMENT ON COLUMN tbl_floor.floor_id    IS '층 ID [Partner: floorId]';
COMMENT ON COLUMN tbl_floor.floor_name  IS '층 원본명 — 지상 11F, 지하 B7 (지하는 F 없음) [Partner: floorName]';
COMMENT ON COLUMN tbl_floor.srt_seq     IS '원본 정렬 순서 (1=15F … 23=B7) [Partner: srtSeq]';
COMMENT ON COLUMN tbl_floor.use_yn      IS '원본 사용 여부 [Partner: useYn]';
COMMENT ON COLUMN tbl_floor.src_upd_dtm IS '원본 최종 수정 일시 [Partner: updDtm]';
COMMENT ON COLUMN tbl_floor.synced_at   IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_floor.deleted_at  IS '전체 동기화 응답에서 빠진 시각 (소프트 삭제, 다시 나타나면 NULL)';

-- 2) 좌석 ───────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_seat (
    seat_id        bigint PRIMARY KEY,
    seat_name      varchar(50)  NOT NULL,
    seat_type_code varchar(20),
    floor_id       integer      NOT NULL,
    is_view        boolean      NOT NULL DEFAULT true,
    src_upd_dtm    timestamptz,
    synced_at      timestamptz  NOT NULL,
    deleted_at     timestamptz
);
CREATE INDEX IF NOT EXISTS ix_seat_floor ON tbl_seat (floor_id) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS ix_seat_name  ON tbl_seat (seat_name);
COMMENT ON TABLE  tbl_seat                IS '좌석 마스터 (Partner POST /hqs/seats)';
COMMENT ON COLUMN tbl_seat.seat_id        IS '좌석 ID [Partner: seatId]';
COMMENT ON COLUMN tbl_seat.seat_name      IS '좌석명 — 예 11N-001 (층+구역문자+번호, 중복 가능) [Partner: seatName]';
COMMENT ON COLUMN tbl_seat.seat_type_code IS '좌석 유형 코드 BENCH·NOL·PIN·TEAM·FOCUS·CONR·DUAL (tbl_code SEAT_TYPE) [Partner: seatTypeCode]';
COMMENT ON COLUMN tbl_seat.floor_id       IS '층 ID — 소프트 참조(FK 없음, 층 목록에 없는 값 존재) [Partner: floorId]';
COMMENT ON COLUMN tbl_seat.is_view        IS '원본 노출 여부 — false 는 화면 제외 [Partner: isView]';
COMMENT ON COLUMN tbl_seat.src_upd_dtm    IS '원본 최종 수정 일시 [Partner: updDtm]';
COMMENT ON COLUMN tbl_seat.synced_at      IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_seat.deleted_at     IS '전체 동기화 응답에서 빠진 시각 (소프트 삭제)';

-- 3) 회의실 ─────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_room (
    room_id        bigint PRIMARY KEY,
    room_name      varchar(50)  NOT NULL,
    room_type_code varchar(20),
    room_capacity  integer,
    floor_id       integer      NOT NULL,
    is_view        boolean      NOT NULL DEFAULT true,
    src_upd_dtm    timestamptz,
    synced_at      timestamptz  NOT NULL,
    deleted_at     timestamptz
);
CREATE INDEX IF NOT EXISTS ix_room_floor ON tbl_room (floor_id) WHERE deleted_at IS NULL;
COMMENT ON TABLE  tbl_room                IS '회의실 마스터 (Partner POST /hqs/rooms)';
COMMENT ON COLUMN tbl_room.room_id        IS '회의실 ID [Partner: roomId]';
COMMENT ON COLUMN tbl_room.room_name      IS '회의실명 — 예 6C-06 [Partner: roomName]';
COMMENT ON COLUMN tbl_room.room_type_code IS '회의실 유형 코드 NORML·EXECU·SPECL·ETC (tbl_code ROOM_TYPE) [Partner: roomTypeCode]';
COMMENT ON COLUMN tbl_room.room_capacity  IS '수용 인원 — 0 은 미입력 취급, 조회 시 tbl_space_ext.capacity 우선 [Partner: roomCapacity]';
COMMENT ON COLUMN tbl_room.floor_id       IS '층 ID — 소프트 참조 [Partner: floorId]';
COMMENT ON COLUMN tbl_room.is_view        IS '원본 노출 여부 [Partner: isView]';
COMMENT ON COLUMN tbl_room.src_upd_dtm    IS '원본 최종 수정 일시 [Partner: updDtm]';
COMMENT ON COLUMN tbl_room.synced_at      IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_room.deleted_at     IS '전체 동기화 응답에서 빠진 시각 (소프트 삭제)';

-- 4) 사물함 그룹 ────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_locker_group (
    locker_group_id   bigint PRIMARY KEY,
    locker_group_name varchar(50) NOT NULL,
    floor_id          integer     NOT NULL,
    synced_at         timestamptz NOT NULL,
    deleted_at        timestamptz
);
COMMENT ON TABLE  tbl_locker_group                   IS '사물함 그룹 (Partner /hqs/lockers 응답의 그룹 필드에서 파생) — 3D 표시·팝업 단위';
COMMENT ON COLUMN tbl_locker_group.locker_group_id   IS '사물함 그룹 ID [Partner: lockerGroupId]';
COMMENT ON COLUMN tbl_locker_group.locker_group_name IS '사물함 그룹명 — 예 11C-L4 [Partner: lockerGroupName]';
COMMENT ON COLUMN tbl_locker_group.floor_id          IS '층 ID — 소프트 참조 [Partner: floorId]';
COMMENT ON COLUMN tbl_locker_group.synced_at         IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_locker_group.deleted_at        IS '응답에서 그룹 소속 칸이 모두 빠진 시각 (소프트 삭제)';

-- 5) 사물함 칸 ──────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_locker (
    locker_row_id    bigint PRIMARY KEY,
    row_name         varchar(50) NOT NULL,
    locker_group_id  bigint      NOT NULL,
    locker_type_code varchar(20),
    floor_id         integer     NOT NULL,
    enabled          boolean     NOT NULL DEFAULT true,
    src_upd_dtm      timestamptz,
    synced_at        timestamptz NOT NULL,
    deleted_at       timestamptz
);
CREATE INDEX IF NOT EXISTS ix_locker_group ON tbl_locker (locker_group_id) WHERE deleted_at IS NULL;
COMMENT ON TABLE  tbl_locker                  IS '사물함 칸 마스터 (Partner POST /hqs/lockers)';
COMMENT ON COLUMN tbl_locker.locker_row_id    IS '사물함 칸 ID [Partner: lockerRowId]';
COMMENT ON COLUMN tbl_locker.row_name         IS '사물함 칸 이름 — {그룹명}-{4자리 번호}, 예 11C-L4-0009 (번호 = 팝업 격자 번호) [Partner: rowName]';
COMMENT ON COLUMN tbl_locker.locker_group_id  IS '소속 사물함 그룹 ID — 소프트 참조 [Partner: lockerGroupId]';
COMMENT ON COLUMN tbl_locker.locker_type_code IS '사물함 유형 코드 PERS·TEAM (tbl_code LOCKER_TYPE) [Partner: lockerTypeCode]';
COMMENT ON COLUMN tbl_locker.floor_id         IS '층 ID — 소프트 참조 [Partner: floorId]';
COMMENT ON COLUMN tbl_locker.enabled          IS '원본 사용 가능 여부 — false 는 화면에서 사용불가 표시 [Partner: enabled]';
COMMENT ON COLUMN tbl_locker.src_upd_dtm      IS '원본 최종 수정 일시 [Partner: updDtm]';
COMMENT ON COLUMN tbl_locker.synced_at        IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_locker.deleted_at       IS '전체 동기화 응답에서 빠진 시각 (소프트 삭제)';

-- 6) 복지시설 ───────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_facility (
    facility_id   bigint PRIMARY KEY,
    facility_name varchar(100) NOT NULL,
    floor_id      integer      NOT NULL,
    src_upd_dtm   timestamptz,
    synced_at     timestamptz  NOT NULL,
    deleted_at    timestamptz
);
COMMENT ON TABLE  tbl_facility               IS '복지시설 마스터 (Partner POST /hqs/facility/welfare/info)';
COMMENT ON COLUMN tbl_facility.facility_id   IS '시설 ID [Partner: facilityId]';
COMMENT ON COLUMN tbl_facility.facility_name IS '시설명 — 예 피트니스센터, 리차지존_주간 [Partner: facilityName]';
COMMENT ON COLUMN tbl_facility.floor_id      IS '층 ID — 소프트 참조 (실측 전부 B1=29) [Partner: floorId]';
COMMENT ON COLUMN tbl_facility.src_upd_dtm   IS '원본 최종 수정 일시 [Partner: updateDtm — 다른 API 의 updDtm 과 이름 다름]';
COMMENT ON COLUMN tbl_facility.synced_at     IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_facility.deleted_at    IS '전체 동기화 응답에서 빠진 시각 (소프트 삭제)';

-- 7) 복지시설 운영시간 ──────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_facility_operating_hour (
    facility_id    bigint   NOT NULL,
    weekday        smallint NOT NULL CHECK (weekday BETWEEN 1 AND 7),
    operate_status boolean  NOT NULL,
    start_time     time,
    end_time       time,
    PRIMARY KEY (facility_id, weekday)
);
COMMENT ON TABLE  tbl_facility_operating_hour                IS '복지시설 요일별 운영시간 (welfare/info 의 operatingHourList). 동기화 시 시설 단위로 전체 교체';
COMMENT ON COLUMN tbl_facility_operating_hour.facility_id    IS '시설 ID — tbl_facility.facility_id [Partner: facilityId]';
COMMENT ON COLUMN tbl_facility_operating_hour.weekday        IS '요일 1~7 — 원본 값 그대로, 1=월/일 기준 미확인(오토에버 문의 C8) [Partner: weekday]';
COMMENT ON COLUMN tbl_facility_operating_hour.operate_status IS '해당 요일 운영 여부 [Partner: operateStatus]';
COMMENT ON COLUMN tbl_facility_operating_hour.start_time     IS '운영 시작 시각 — 미운영일은 NULL [Partner: startTime]';
COMMENT ON COLUMN tbl_facility_operating_hour.end_time       IS '운영 종료 시각 — 미운영일은 NULL [Partner: endTime]';

-- 8) 복지시설 프로그램 ──────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_facility_program (
    program_id           bigint PRIMARY KEY,
    facility_id          bigint       NOT NULL,
    program_name         varchar(200) NOT NULL,
    program_start_dtm    timestamptz,
    program_end_dtm      timestamptz,
    duration_max_persons integer,
    src_upd_dtm          timestamptz,
    synced_at            timestamptz  NOT NULL,
    deleted_at           timestamptz
);
CREATE INDEX IF NOT EXISTS ix_program_facility ON tbl_facility_program (facility_id);
COMMENT ON TABLE  tbl_facility_program                      IS '복지시설 프로그램 (Partner POST /hqs/facility/programs/info). 응답에서 빠져도 삭제하지 않음(과거 예약이 참조)';
COMMENT ON COLUMN tbl_facility_program.program_id           IS '프로그램 ID [Partner: programId]';
COMMENT ON COLUMN tbl_facility_program.facility_id          IS '소속 시설 ID — 소프트 참조 [Partner: facilityId]';
COMMENT ON COLUMN tbl_facility_program.program_name         IS '프로그램명 — 예 [10월 1째주] 줌바 프로그램 [Partner: programName]';
COMMENT ON COLUMN tbl_facility_program.program_start_dtm    IS '프로그램 운영 시작 일시 [Partner: programStartDtm]';
COMMENT ON COLUMN tbl_facility_program.program_end_dtm      IS '프로그램 운영 종료 일시 — 9999-12-31 은 상시 운영 [Partner: programEndDtm]';
COMMENT ON COLUMN tbl_facility_program.duration_max_persons IS '회차(시간대)당 최대 인원 [Partner: durationMaxPersons]';
COMMENT ON COLUMN tbl_facility_program.src_upd_dtm          IS '원본 최종 수정 일시 [Partner: updateDtm]';
COMMENT ON COLUMN tbl_facility_program.synced_at            IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_facility_program.deleted_at           IS '응답에서 빠진 시각 — 정보용 표시일 뿐 행은 유지';

-- 9) CCTV 혼잡도 측정 지점 ──────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_congestion_post (
    post_id    bigint PRIMARY KEY,
    post_name  varchar(100) NOT NULL,
    floor_id   integer      NOT NULL,
    park_yn    boolean      NOT NULL DEFAULT false,
    synced_at  timestamptz  NOT NULL,
    deleted_at timestamptz
);
COMMENT ON TABLE  tbl_congestion_post            IS 'CCTV 혼잡도 측정 지점 (Partner POST /hqs/cctv/congestion 응답에서 파생)';
COMMENT ON COLUMN tbl_congestion_post.post_id    IS '측정 지점 ID [Partner: congestionPostInfoId]';
COMMENT ON COLUMN tbl_congestion_post.post_name  IS '측정 지점명 — 예 연결통로 남쪽 [Partner: congestionPostName]';
COMMENT ON COLUMN tbl_congestion_post.floor_id   IS '층 ID — 소프트 참조 [Partner: floorId]';
COMMENT ON COLUMN tbl_congestion_post.park_yn    IS '주차장 구역 여부 [Partner: parkYn]';
COMMENT ON COLUMN tbl_congestion_post.synced_at  IS '마지막으로 동기화 응답에서 확인된 시각';
COMMENT ON COLUMN tbl_congestion_post.deleted_at IS '응답에서 빠진 시각 (소프트 삭제)';


-- ═════════════════════════════════════════════════════════════════════
-- 보완 (우리 관리 — 동기화가 건드리지 않음, 관리 API 로 수정)
-- ═════════════════════════════════════════════════════════════════════

-- 10) 화면 층 목록 ──────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_floor_display (
    floor_code       varchar(10) PRIMARY KEY,
    display_name     varchar(20) NOT NULL,
    partner_floor_id integer UNIQUE,
    sort_order       integer     NOT NULL,
    visible          boolean     NOT NULL DEFAULT true,
    unity_floor_key  varchar(50),
    updated_at       timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE  tbl_floor_display                  IS '화면 층 목록 (전층·PH 포함). 조회 API 의 floor 파라미터 기준';
COMMENT ON COLUMN tbl_floor_display.floor_code       IS '층 코드 — API 파라미터 키 (ALL=전층, PH2, PH1, 15F … B7F)';
COMMENT ON COLUMN tbl_floor_display.display_name     IS '화면 표기명';
COMMENT ON COLUMN tbl_floor_display.partner_floor_id IS '연결된 Partner 층 ID (tbl_floor.floor_id). ALL·PH 처럼 원본에 없으면 NULL';
COMMENT ON COLUMN tbl_floor_display.sort_order       IS '화면 정렬 순서 (작을수록 위)';
COMMENT ON COLUMN tbl_floor_display.visible          IS '화면 노출 여부';
COMMENT ON COLUMN tbl_floor_display.unity_floor_key  IS 'Unity 층 오브젝트 키 (Unity 담당자와 합의, NULL 이면 floor_code 사용)';
COMMENT ON COLUMN tbl_floor_display.updated_at       IS '최종 수정 시각';

-- 11) 공간 보완 정보 ────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_space_ext (
    space_type       varchar(20) NOT NULL CHECK (space_type IN ('SEAT','ROOM','LOCKER_GROUP','FACILITY','CONGESTION_POST')),
    space_id         bigint      NOT NULL,
    zone_name        varchar(50),
    usage_name       varchar(50),
    building_name    varchar(50),
    capacity         integer,
    grid_cols        integer,
    unity_object_key varchar(100),
    hidden           boolean     NOT NULL DEFAULT false,
    memo             varchar(200),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (space_type, space_id)
);
COMMENT ON TABLE  tbl_space_ext                  IS '공간 보완 정보 — Partner API 에 없는 값(구역·용도·동·정원·격자·Unity 키·숨김). 행이 없으면 기본값으로 동작';
COMMENT ON COLUMN tbl_space_ext.space_type       IS '공간 유형 SEAT·ROOM·LOCKER_GROUP·FACILITY·CONGESTION_POST';
COMMENT ON COLUMN tbl_space_ext.space_id         IS '공간 ID — 유형별 원본 PK (seat_id·room_id·locker_group_id·facility_id·post_id)';
COMMENT ON COLUMN tbl_space_ext.zone_name        IS '구역명 — 예 A구역 (검색 결과 표시, Gap C5)';
COMMENT ON COLUMN tbl_space_ext.usage_name       IS '용도명 — 예 업무공간, 세미나실 (Gap C5)';
COMMENT ON COLUMN tbl_space_ext.building_name    IS '건물(동)명 — 예 본관 (순위 위치 표시, Gap C5)';
COMMENT ON COLUMN tbl_space_ext.capacity         IS '정원 보완 — 시설 정원(Gap W1), 회의실 capacity 0 보정';
COMMENT ON COLUMN tbl_space_ext.grid_cols        IS '사물함 그룹 팝업 격자 열 수 (Gap L3, NULL 이면 3)';
COMMENT ON COLUMN tbl_space_ext.unity_object_key IS 'Unity 3D 오브젝트 키 (Gap C4, NULL 이면 공간 이름을 키로 사용)';
COMMENT ON COLUMN tbl_space_ext.hidden           IS '화면 제외 여부 — 테스트 데이터 등 (Gap C6)';
COMMENT ON COLUMN tbl_space_ext.memo             IS '관리 메모';
COMMENT ON COLUMN tbl_space_ext.updated_at       IS '최종 수정 시각';

-- 12) 코드표 ────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_code (
    code_group varchar(30) NOT NULL,
    code       varchar(30) NOT NULL,
    code_name  varchar(50) NOT NULL,
    sort_order integer     NOT NULL DEFAULT 0,
    PRIMARY KEY (code_group, code)
);
COMMENT ON TABLE  tbl_code            IS '코드표 — 원본 코드의 화면 표시명 (Gap C8)';
COMMENT ON COLUMN tbl_code.code_group IS '코드 그룹 SEAT_TYPE·ROOM_TYPE·LOCKER_TYPE·SEAT_USAGE·RESERVATION_STATUS';
COMMENT ON COLUMN tbl_code.code       IS '원본 코드값';
COMMENT ON COLUMN tbl_code.code_name  IS '표시명 — 의미 미확인 코드는 code 그대로';
COMMENT ON COLUMN tbl_code.sort_order IS '그룹 내 정렬 순서';


-- ═════════════════════════════════════════════════════════════════════
-- 현재 상태
-- ═════════════════════════════════════════════════════════════════════

-- 13) 좌석 현재 이용 ────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_seat_usage_current (
    seat_id         bigint PRIMARY KEY,
    usage_id        bigint      NOT NULL,
    seat_usage      varchar(20) NOT NULL,
    floor_id        integer     NOT NULL,
    department_id   varchar(20),
    department_name varchar(100),
    observed_at     timestamptz NOT NULL
);
COMMENT ON TABLE  tbl_seat_usage_current                 IS '좌석 현재 이용 (Partner POST /hqs/seats/usage) — 5분 스냅샷마다 전체 교체. 없는 좌석 = 미사용';
COMMENT ON COLUMN tbl_seat_usage_current.seat_id         IS '좌석 ID — 좌석당 1행(중복 제거 후) [Partner: seatId]';
COMMENT ON COLUMN tbl_seat_usage_current.usage_id        IS '이용 ID [Partner: usageId]';
COMMENT ON COLUMN tbl_seat_usage_current.seat_usage      IS '이용 상태 CHECKED_IN(사용)·NOT_CHECKED_IN(예약) — 중복 시 CHECKED_IN 우선 [Partner: seatUsage]';
COMMENT ON COLUMN tbl_seat_usage_current.floor_id        IS '층 ID [Partner: floorId]';
COMMENT ON COLUMN tbl_seat_usage_current.department_id   IS '이용 부서 ID — 앞자리 0 포함 문자열 [Partner: departmentId]';
COMMENT ON COLUMN tbl_seat_usage_current.department_name IS '이용 부서명 [Partner: departmentName]';
COMMENT ON COLUMN tbl_seat_usage_current.observed_at     IS '이 상태를 받은 시각';


-- ═════════════════════════════════════════════════════════════════════
-- 이력
-- ═════════════════════════════════════════════════════════════════════

-- 14) 좌석 이용 스냅샷 ──────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_seat_usage_snapshot (
    snapshot_at   timestamptz NOT NULL,
    seat_id       bigint      NOT NULL,
    usage_id      bigint      NOT NULL,
    seat_usage    varchar(20) NOT NULL,
    floor_id      integer     NOT NULL,
    department_id varchar(20),
    PRIMARY KEY (seat_id, snapshot_at)
);
COMMENT ON TABLE  tbl_seat_usage_snapshot               IS '좌석 이용 스냅샷 원본 단위 (5분 슬롯) — 재계산·감사용, 보존 90일';
COMMENT ON COLUMN tbl_seat_usage_snapshot.snapshot_at   IS '스냅샷 슬롯 시각 (KST 기준 5분 단위 절삭)';
COMMENT ON COLUMN tbl_seat_usage_snapshot.seat_id       IS '좌석 ID [Partner: seatId]';
COMMENT ON COLUMN tbl_seat_usage_snapshot.usage_id      IS '이용 ID [Partner: usageId]';
COMMENT ON COLUMN tbl_seat_usage_snapshot.seat_usage    IS '이용 상태 CHECKED_IN·NOT_CHECKED_IN [Partner: seatUsage]';
COMMENT ON COLUMN tbl_seat_usage_snapshot.floor_id      IS '층 ID [Partner: floorId]';
COMMENT ON COLUMN tbl_seat_usage_snapshot.department_id IS '이용 부서 ID [Partner: departmentId]';

-- 15) 층별 이용 스냅샷 ──────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_usage_floor_snapshot (
    space_type     varchar(20) NOT NULL,
    floor_id       integer     NOT NULL,
    snapshot_at    timestamptz NOT NULL,
    total_count    integer     NOT NULL,
    in_use_count   integer     NOT NULL,
    reserved_count integer     NOT NULL,
    PRIMARY KEY (space_type, floor_id, snapshot_at)
);
COMMENT ON TABLE  tbl_usage_floor_snapshot                IS '층별 이용 스냅샷 (5분 슬롯) — 통계·추이의 기본 재료, 보존 13개월';
COMMENT ON COLUMN tbl_usage_floor_snapshot.space_type     IS '공간 유형 SEAT (ROOM·LOCKER 는 이용정보 구조 확인 후 추가)';
COMMENT ON COLUMN tbl_usage_floor_snapshot.floor_id       IS 'Partner 층 ID';
COMMENT ON COLUMN tbl_usage_floor_snapshot.snapshot_at    IS '스냅샷 슬롯 시각 (KST 5분 단위)';
COMMENT ON COLUMN tbl_usage_floor_snapshot.total_count    IS '그 시점 노출 대상 공간 수 (분모)';
COMMENT ON COLUMN tbl_usage_floor_snapshot.in_use_count   IS '사용 중 수 (좌석: CHECKED_IN)';
COMMENT ON COLUMN tbl_usage_floor_snapshot.reserved_count IS '예약(미입실) 수 (좌석: NOT_CHECKED_IN)';

-- 16) 좌석 이용 세션 ────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_seat_usage_session (
    usage_id              bigint PRIMARY KEY,
    seat_id               bigint      NOT NULL,
    floor_id              integer     NOT NULL,
    department_id         varchar(20),
    department_name       varchar(100),
    usage_date            date        NOT NULL,
    first_seen_at         timestamptz NOT NULL,
    last_seen_at          timestamptz NOT NULL,
    first_checked_in_at   timestamptz,
    last_checked_in_at    timestamptz,
    checked_in_snapshots  integer     NOT NULL DEFAULT 0,
    last_status           varchar(20) NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_session_date ON tbl_seat_usage_session (usage_date, floor_id);
CREATE INDEX IF NOT EXISTS ix_session_seat ON tbl_seat_usage_session (seat_id, usage_date);
COMMENT ON TABLE  tbl_seat_usage_session                      IS '좌석 이용 세션 (usageId 단위, 스냅샷에서 파생) — 총 사용 수·평균 사용시간·순위의 재료';
COMMENT ON COLUMN tbl_seat_usage_session.usage_id             IS '이용 ID [Partner: usageId]';
COMMENT ON COLUMN tbl_seat_usage_session.seat_id              IS '좌석 ID';
COMMENT ON COLUMN tbl_seat_usage_session.floor_id             IS '층 ID';
COMMENT ON COLUMN tbl_seat_usage_session.department_id        IS '이용 부서 ID';
COMMENT ON COLUMN tbl_seat_usage_session.department_name      IS '이용 부서명';
COMMENT ON COLUMN tbl_seat_usage_session.usage_date           IS '이용일 — first_seen_at 의 KST 날짜 (기간 통계 기준일)';
COMMENT ON COLUMN tbl_seat_usage_session.first_seen_at        IS '처음 관측된 스냅샷 시각';
COMMENT ON COLUMN tbl_seat_usage_session.last_seen_at         IS '마지막 관측된 스냅샷 시각';
COMMENT ON COLUMN tbl_seat_usage_session.first_checked_in_at  IS 'CHECKED_IN 으로 처음 관측된 시각 (근사 입실 시각)';
COMMENT ON COLUMN tbl_seat_usage_session.last_checked_in_at   IS 'CHECKED_IN 으로 마지막 관측된 시각 (근사 퇴실 시각)';
COMMENT ON COLUMN tbl_seat_usage_session.checked_in_snapshots IS 'CHECKED_IN 으로 관측된 스냅샷 수 — × 주기(분) = 근사 사용시간(오차 ±주기, Gap S3)';
COMMENT ON COLUMN tbl_seat_usage_session.last_status          IS '마지막 관측 상태 CHECKED_IN·NOT_CHECKED_IN';

-- 17) 복지시설 예약 ─────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_facility_reservation (
    reservation_id          bigint PRIMARY KEY,
    program_id              bigint      NOT NULL,
    facility_id             bigint      NOT NULL,
    floor_id                integer     NOT NULL,
    department_id           varchar(20),
    department_name         varchar(100),
    reservation_start_dtm   timestamptz NOT NULL,
    reservation_end_dtm     timestamptz NOT NULL,
    reservation_status_code varchar(10) NOT NULL,
    reserved_dtm            timestamptz,
    canceled_dtm            timestamptz,
    src_update_dtm          timestamptz,
    first_seen_at           timestamptz NOT NULL,
    last_seen_at            timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_resv_facility_start ON tbl_facility_reservation (facility_id, reservation_start_dtm);
COMMENT ON TABLE  tbl_facility_reservation                         IS '복지시설 예약 누적 (Partner POST /hqs/facility/reservations/info) — 응답에서 빠져도 삭제 안 함(Gap W2)';
COMMENT ON COLUMN tbl_facility_reservation.reservation_id          IS '예약 ID [Partner: reservationId]';
COMMENT ON COLUMN tbl_facility_reservation.program_id              IS '프로그램 ID [Partner: programId]';
COMMENT ON COLUMN tbl_facility_reservation.facility_id             IS '시설 ID [Partner: facilityId]';
COMMENT ON COLUMN tbl_facility_reservation.floor_id                IS '층 ID [Partner: floorId]';
COMMENT ON COLUMN tbl_facility_reservation.department_id           IS '예약 부서 ID — 앞자리 0 포함 문자열 [Partner: departmentId]';
COMMENT ON COLUMN tbl_facility_reservation.department_name         IS '예약 부서명 [Partner: departmentName]';
COMMENT ON COLUMN tbl_facility_reservation.reservation_start_dtm   IS '이용 시작 일시 [Partner: reservationStartDtm]';
COMMENT ON COLUMN tbl_facility_reservation.reservation_end_dtm     IS '이용 종료 일시 — 원본은 :59 로 끝남(예 12:59) [Partner: reservationEndDtm]';
COMMENT ON COLUMN tbl_facility_reservation.reservation_status_code IS '예약 상태 PROGR·COMPL·CANCL(취소) — 의미 일부 미확인(C8) [Partner: reservationStatusCode]';
COMMENT ON COLUMN tbl_facility_reservation.reserved_dtm            IS '예약한 일시 [Partner: reservedDtm]';
COMMENT ON COLUMN tbl_facility_reservation.canceled_dtm            IS '취소 일시 — CANCL 일 때만 값 [Partner: canceledDtm]';
COMMENT ON COLUMN tbl_facility_reservation.src_update_dtm          IS '원본 최종 수정 일시 [Partner: updateDtm]';
COMMENT ON COLUMN tbl_facility_reservation.first_seen_at           IS '처음 수집된 시각';
COMMENT ON COLUMN tbl_facility_reservation.last_seen_at            IS '마지막으로 응답에서 확인된 시각';

-- 18) CCTV 혼잡도 측정 이력 ─────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_congestion_measure (
    post_id      bigint      NOT NULL,
    measured_at  timestamptz NOT NULL,
    object_count integer,
    share_rate   numeric(6,2),
    status_name  varchar(20),
    PRIMARY KEY (post_id, measured_at)
);
COMMENT ON TABLE  tbl_congestion_measure              IS 'CCTV 혼잡도 측정 이력 (1분 수집, 같은 측정시각은 1회만 저장) — 보존 13개월';
COMMENT ON COLUMN tbl_congestion_measure.post_id      IS '측정 지점 ID [Partner: congestionPostInfoId]';
COMMENT ON COLUMN tbl_congestion_measure.measured_at  IS '측정 일시 [Partner: measurementDateTime]';
COMMENT ON COLUMN tbl_congestion_measure.object_count IS '감지 객체(인원) 수 합계 [Partner: objectCountSum]';
COMMENT ON COLUMN tbl_congestion_measure.share_rate   IS '점유율 합계(%) [Partner: shareRateSum]';
COMMENT ON COLUMN tbl_congestion_measure.status_name  IS '혼잡 상태명 — 실측값 여유 [Partner: congestionStatusName]';


-- ═════════════════════════════════════════════════════════════════════
-- 집계 (영구 보존)
-- ═════════════════════════════════════════════════════════════════════

-- 19) 시간대별 ──────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_usage_hourly (
    space_type   varchar(20)   NOT NULL,
    floor_id     integer       NOT NULL,
    bucket_at    timestamptz   NOT NULL,
    sample_count integer       NOT NULL,
    total_avg    numeric(10,2) NOT NULL,
    in_use_avg   numeric(10,2) NOT NULL,
    in_use_max   integer       NOT NULL,
    reserved_avg numeric(10,2) NOT NULL,
    PRIMARY KEY (space_type, floor_id, bucket_at)
);
COMMENT ON TABLE  tbl_usage_hourly              IS '시간대별 이용 집계 (tbl_usage_floor_snapshot 에서 계산, 멱등 재계산)';
COMMENT ON COLUMN tbl_usage_hourly.space_type   IS '공간 유형 SEAT·ROOM·LOCKER·FACILITY';
COMMENT ON COLUMN tbl_usage_hourly.floor_id     IS 'Partner 층 ID (전층은 조회 시 합산)';
COMMENT ON COLUMN tbl_usage_hourly.bucket_at    IS '시간 버킷 시작 시각 (KST 정시)';
COMMENT ON COLUMN tbl_usage_hourly.sample_count IS '버킷에 들어간 스냅샷 수 — 12 = 완전, 미만이면 수집 누락 구간';
COMMENT ON COLUMN tbl_usage_hourly.total_avg    IS '노출 대상 수 평균 (분모)';
COMMENT ON COLUMN tbl_usage_hourly.in_use_avg   IS '사용 중 수 평균';
COMMENT ON COLUMN tbl_usage_hourly.in_use_max   IS '사용 중 수 최대';
COMMENT ON COLUMN tbl_usage_hourly.reserved_avg IS '예약(미입실) 수 평균';

-- 20) 일별 ──────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_usage_daily (
    space_type        varchar(20)   NOT NULL,
    floor_id          integer       NOT NULL,
    usage_date        date          NOT NULL,
    total_avg         numeric(10,2) NOT NULL,
    in_use_avg        numeric(10,2) NOT NULL,
    usage_rate        numeric(5,2)  NOT NULL,
    session_count     integer       NOT NULL,
    avg_usage_minutes numeric(8,2),
    PRIMARY KEY (space_type, floor_id, usage_date)
);
COMMENT ON TABLE  tbl_usage_daily                   IS '일별 이용 집계 (매일 00:10 전일 확정, 재계산 API 로 갱신 가능)';
COMMENT ON COLUMN tbl_usage_daily.space_type        IS '공간 유형 SEAT·ROOM·LOCKER·FACILITY';
COMMENT ON COLUMN tbl_usage_daily.floor_id          IS 'Partner 층 ID';
COMMENT ON COLUMN tbl_usage_daily.usage_date        IS '집계일 (KST)';
COMMENT ON COLUMN tbl_usage_daily.total_avg         IS '운영시간대 노출 대상 수 평균';
COMMENT ON COLUMN tbl_usage_daily.in_use_avg        IS '운영시간대 사용 중 수 평균';
COMMENT ON COLUMN tbl_usage_daily.usage_rate        IS '사용률(%) = in_use_avg / total_avg × 100';
COMMENT ON COLUMN tbl_usage_daily.session_count     IS '총 사용 수 — 그날 체크인된 세션 수';
COMMENT ON COLUMN tbl_usage_daily.avg_usage_minutes IS '평균 사용시간(분) — 세션 checked_in_snapshots × 주기 평균';


-- ═════════════════════════════════════════════════════════════════════
-- 운영
-- ═════════════════════════════════════════════════════════════════════

-- 21) 동기화 로그 ───────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_sync_log (
    sync_log_id    bigserial PRIMARY KEY,
    job_name       varchar(40) NOT NULL,
    started_at     timestamptz NOT NULL,
    ended_at       timestamptz,
    status         varchar(10) NOT NULL,
    fetched_count  integer,
    upserted_count integer,
    deleted_count  integer,
    http_status    integer,
    message        varchar(1000)
);
CREATE INDEX IF NOT EXISTS ix_sync_log_job ON tbl_sync_log (job_name, started_at DESC);
COMMENT ON TABLE  tbl_sync_log                IS '동기화 실행 로그 — 서비스 상태 판정 근거, 보존 90일';
COMMENT ON COLUMN tbl_sync_log.sync_log_id    IS '로그 ID';
COMMENT ON COLUMN tbl_sync_log.job_name       IS '잡 이름 — MASTER_FLOOR·MASTER_SEAT·USAGE_SEAT·RESERVATION·CONGESTION·AGGREGATE·RETENTION 등';
COMMENT ON COLUMN tbl_sync_log.started_at     IS '시작 시각';
COMMENT ON COLUMN tbl_sync_log.ended_at       IS '종료 시각 (RUNNING 이면 NULL)';
COMMENT ON COLUMN tbl_sync_log.status         IS '결과 RUNNING·SUCCESS·FAIL·SKIP(이전 실행 중이라 건너뜀)';
COMMENT ON COLUMN tbl_sync_log.fetched_count  IS 'Partner 응답 건수';
COMMENT ON COLUMN tbl_sync_log.upserted_count IS '저장(INSERT/UPDATE) 건수';
COMMENT ON COLUMN tbl_sync_log.deleted_count  IS '소프트 삭제 건수';
COMMENT ON COLUMN tbl_sync_log.http_status    IS '실패 시 HTTP 상태 코드';
COMMENT ON COLUMN tbl_sync_log.message        IS '실패·경고 메시지 (1000자 절삭)';

-- 22) 구조 미정 API 원문 ────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS tbl_raw_payload (
    raw_id     bigserial PRIMARY KEY,
    endpoint   varchar(100) NOT NULL,
    fetched_at timestamptz  NOT NULL,
    item_count integer,
    payload    jsonb        NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_raw_payload ON tbl_raw_payload (endpoint, fetched_at DESC);
COMMENT ON TABLE  tbl_raw_payload            IS '구조 미정 API 원문 보관 (rooms/usage, lockers/usage — Gap R1·L1 해소 전) — 보존 14일';
COMMENT ON COLUMN tbl_raw_payload.raw_id     IS '원문 ID';
COMMENT ON COLUMN tbl_raw_payload.endpoint   IS 'Partner 엔드포인트 경로 — 예 /hqs/rooms/usage';
COMMENT ON COLUMN tbl_raw_payload.fetched_at IS '수집 시각';
COMMENT ON COLUMN tbl_raw_payload.item_count IS '응답 items 건수 (totalCount)';
COMMENT ON COLUMN tbl_raw_payload.payload    IS '응답 원문 JSON 전체';
