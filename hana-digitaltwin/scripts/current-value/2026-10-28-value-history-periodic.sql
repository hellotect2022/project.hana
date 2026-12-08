-- =====================================================================================
-- 실시간 값 이력 재설계 (2026-10-28)
--   tbl_device_value_history = 장비 단위 JSONB 스냅샷. event 서버가 쓴다.
--     PERIODIC  5분마다, 지난 저장 이후 새 값이 들어온 장비만 (현재값 테이블에서 통째로 복사)
--     CHANGE    스키마 historyMode=CHANGE 인 태그 값이 바뀐 순간
--     EVENT     이벤트 발생 순간 (event_id 함께)
--   tbl_device_value_history_state = 장비별 마지막으로 이력에 넣은 원본 시각(updated_at).
--     이보다 새 값이 없으면 PERIODIC 이 건너뛴다 → Kafka 가 끊겨도 같은 행이 쌓이지 않는다.
--   보존: 관리자 화면 "로그 보관 기간" 의 DEVICE_VALUE_HISTORY (기본 365일, 매일 03시 drop_chunks)
--   압축: 30일 지난 청크 (압축돼도 SELECT 는 그대로 된다)
--
-- 실행 순서: 이 스크립트 → event 서버 hdt.value-history.enabled=true 로 재기동
-- 88 에서 트랜잭션+ROLLBACK 으로 검증함 (2026-10-28, 10,122대 0.13초)
-- =====================================================================================
SET search_path TO core, public;

BEGIN;

-- 0) 기존 테이블은 0건(파이프라인이 꺼져 있었음). 하이퍼테이블 전환 전에 비우고 공간도 돌려받는다
SELECT count(*) AS before_rows FROM tbl_device_value_history;   -- 0 이어야 한다. 0 이 아니면 여기서 멈추고 확인
TRUNCATE tbl_device_value_history;

-- 1) 컬럼 추가
ALTER TABLE tbl_device_value_history
    ADD COLUMN IF NOT EXISTS source_updated_at timestamptz,
    ADD COLUMN IF NOT EXISTS trigger_type      varchar(16) NOT NULL DEFAULT 'PERIODIC',
    ADD COLUMN IF NOT EXISTS event_id          uuid;

COMMENT ON TABLE  tbl_device_value_history IS '장비 실시간 값 이력 — 장비 단위 JSONB 스냅샷 (event 서버 기록, 2026-10-28)';
COMMENT ON COLUMN tbl_device_value_history.created_at        IS '저장 시각. PERIODIC=5분 단위로 맞춘 시각, CHANGE=저장 시각, EVENT=이벤트 발생 시각';
COMMENT ON COLUMN tbl_device_value_history.points            IS '그 시각의 현재값(tbl_device_current_value.points). historyMode=NONE 태그는 뺀다';
COMMENT ON COLUMN tbl_device_value_history.source_updated_at IS '값의 원본 시각 (tbl_device_current_value.updated_at)';
COMMENT ON COLUMN tbl_device_value_history.trigger_type      IS '저장 이유 PERIODIC / CHANGE / EVENT';
COMMENT ON COLUMN tbl_device_value_history.event_id          IS 'EVENT 일 때 tbl_event.event_id';

-- 2) 하이퍼테이블 (하루 단위 청크 — 보존 삭제가 하루 단위로 정확해진다)
SELECT create_hypertable('core.tbl_device_value_history', by_range('created_at', INTERVAL '1 day'),
                         create_default_indexes => false);

-- 3) 압축 — 장비별로 묶어 시간 역순. 30일 지난 청크부터
ALTER TABLE tbl_device_value_history SET (
    timescaledb.compress,
    timescaledb.compress_segmentby = 'device_id',
    timescaledb.compress_orderby   = 'created_at DESC'
);
SELECT add_compression_policy('core.tbl_device_value_history', INTERVAL '30 days');

-- 4) 장비별 마지막 저장 원본 시각
CREATE TABLE IF NOT EXISTS tbl_device_value_history_state (
    device_id      bigint      PRIMARY KEY,
    last_source_at timestamptz NOT NULL,
    last_saved_at  timestamptz NOT NULL
);
COMMENT ON TABLE  tbl_device_value_history_state IS '값 이력 — 장비별 마지막으로 저장한 원본 시각. PERIODIC 중복 방지용 (event 서버 전용)';
COMMENT ON COLUMN tbl_device_value_history_state.last_source_at IS '마지막 이력 행의 source_updated_at (가장 큰 값)';
COMMENT ON COLUMN tbl_device_value_history_state.last_saved_at  IS '마지막으로 이력을 쓴 시각';

-- 5) 보존 정책 행 (관리자 화면 "로그 보관 기간"에 나온다). 88 에는 이미 DEVICE_VALUE_HISTORY 365일 행이 있다 — 없을 때만 넣는다
INSERT INTO tbl_log_retention_policy (policy_key, retention_days, description, created_at, updated_at)
SELECT 'DEVICE_VALUE_HISTORY', 365, '장비 실시간 값 이력 (tbl_device_value_history). 하루 단위로 지운다', now(), now()
 WHERE NOT EXISTS (SELECT 1 FROM tbl_log_retention_policy WHERE policy_key = 'DEVICE_VALUE_HISTORY');

COMMIT;

-- 공간 회수(트랜잭션 밖에서) — TRUNCATE 로 이미 대부분 돌아온다
VACUUM ANALYZE tbl_device_value_history;

-- ---------------------------------------------------------------------------------
-- 확인
-- ---------------------------------------------------------------------------------
-- SELECT * FROM timescaledb_information.hypertables WHERE hypertable_name = 'tbl_device_value_history';
-- SELECT job_id, proc_name, schedule_interval, config FROM timescaledb_information.jobs WHERE hypertable_name = 'tbl_device_value_history';
-- SELECT trigger_type, count(*), min(created_at), max(created_at) FROM tbl_device_value_history GROUP BY 1;
-- SELECT pg_size_pretty(hypertable_size('core.tbl_device_value_history'));
