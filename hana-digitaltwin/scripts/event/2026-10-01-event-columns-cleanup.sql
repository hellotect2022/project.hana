-- ============================================================================
-- 2026-10-01  tbl_event 컬럼 정리 — active / created_at / updated_at / condition_kind / legacy_alarm_id 삭제,
--             활성 판정을 cleared_at IS NULL 로 단일화, 구 계보 테이블 정리
--
-- 배경  active(boolean) 과 cleared_at(시각) 이 같은 사실을 두 번 들고 있었다. 시각을 남기고 boolean 을 지운다.
--       created_at ≈ occurred_at, updated_at 은 cleared_at/acked_at 로 대체된다.
--       condition_kind 는 operator 로 판별(EQ=일치)하므로 폐기. legacy_alarm_id 는 9/4 이관 흔적.
--       화면 "완료 여부" 기준도 acked_at → cleared_at 으로 바뀐다(코드).
--
-- ⚠ 3단계. 부분 유니크 인덱스 술어가 바뀌므로(WHERE active → WHERE cleared_at IS NULL)
--   신코드 INSERT 의 ON CONFLICT ... WHERE cleared_at IS NULL 이 **기존 인덱스를 찾을 수 있어야** 한다.
--   [A] 코드 배포 전  : 새 인덱스 추가 + 구 컬럼 nullable (구 인덱스와 공존 — 구코드도 active=true & cleared_at null 을 함께 쓰므로 둘 다 만족)
--                      ★ 2026-10-01 14:22 운영에서 A 를 건너뛰고 신코드가 떠서 "bad SQL grammar" 로 사건형 이벤트가 유실됐다. A 가 먼저다.
--   [B] 코드 배포     : event + digitaltwin (프론트 포함)
--   [C] 코드 배포 후  : 구 인덱스·컬럼 DROP, purge 함수 갱신, 구 계보 테이블 정리
--   ddl-auto=update 는 컬럼을 지우지 않으므로 [C] 는 반드시 수동이다.
--
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================


-- ────────────────────────────────────────────────────────────────────────────
-- [A] 코드 배포 전
-- ────────────────────────────────────────────────────────────────────────────

-- A-0. 현황 — active 와 cleared_at 이 어긋난 행이 있으면 안 된다(0행이어야 정상)
SELECT count(*) AS mismatched
  FROM core.tbl_event
 WHERE (active = true  AND cleared_at IS NOT NULL)
    OR (active = false AND cleared_at IS NULL);
-- 어긋난 행이 있으면 아래로 맞춘다(과거 수동 수정 흔적 등). cleared_at 이 정본이 되므로 그쪽에 맞춘다.
-- UPDATE core.tbl_event SET cleared_at = coalesce(updated_at, occurred_at) WHERE active = false AND cleared_at IS NULL;
-- UPDATE core.tbl_event SET cleared_at = NULL WHERE active = true AND cleared_at IS NOT NULL;

-- A-1. 새 부분 유니크 인덱스 (구 uk_event_active 와 공존)
--      ⚠ 이게 없으면 신코드 INSERT 의 ON CONFLICT ... WHERE cleared_at IS NULL 이
--        "no unique or exclusion constraint matching the ON CONFLICT specification"(42P10) 으로 실패한다.
--        Spring 은 이를 "bad SQL grammar" 로 보고한다.
CREATE UNIQUE INDEX IF NOT EXISTS uk_event_open
    ON core.tbl_event (rule_id, device_id, point_id) WHERE cleared_at IS NULL;

-- A-2. 신코드가 더 이상 채우지 않는 컬럼을 nullable 로 — 안 그러면 NOT NULL 위반(23502)으로 INSERT 가 죽는다.
--      active 는 DEFAULT 도 지운다: 기본값 true 가 남아 있으면 사건형 행(cleared_at 있음)이 active=true 로 들어가
--      구 인덱스 uk_event_active(WHERE active) 에 걸려 같은 버튼 두 번째 누름이 유니크 위반이 된다.
--      NULL 이면 WHERE active 에서 제외되므로 안전하다. 구코드는 active=true 를 명시해 넣으므로 영향 없음.
ALTER TABLE core.tbl_event ALTER COLUMN active     DROP NOT NULL;
ALTER TABLE core.tbl_event ALTER COLUMN active     DROP DEFAULT;
ALTER TABLE core.tbl_event ALTER COLUMN created_at DROP NOT NULL;
ALTER TABLE core.tbl_event ALTER COLUMN updated_at DROP NOT NULL;

-- A-3. 확인
SELECT indexname, indexdef FROM pg_indexes
 WHERE schemaname = 'core' AND tablename = 'tbl_event' AND indexname IN ('uk_event_active', 'uk_event_open');
-- → 2행
SELECT column_name, is_nullable, column_default FROM information_schema.columns
 WHERE table_schema = 'core' AND table_name = 'tbl_event'
   AND column_name IN ('active', 'created_at', 'updated_at');
-- → 셋 다 is_nullable=YES, active 의 column_default 는 비어 있어야 한다


-- ────────────────────────────────────────────────────────────────────────────
-- [C] 코드 배포 후 — 구코드가 완전히 내려간 뒤에만
-- ────────────────────────────────────────────────────────────────────────────

-- C-1. 구 인덱스 제거
DROP INDEX IF EXISTS core.uk_event_active;

-- C-2. 컬럼 삭제 (멱등)
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS active;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS created_at;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS updated_at;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS condition_kind;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS legacy_alarm_id;

-- C-3. 보관 정책 함수 — active=false 대신 cleared_at IS NOT NULL
CREATE OR REPLACE FUNCTION core.purge_events(retain_months int DEFAULT 2)
RETURNS TABLE (deleted_actions bigint, deleted_events bigint)
LANGUAGE plpgsql AS $$
DECLARE
    cutoff timestamptz := now() - make_interval(months => retain_months);
    n_actions bigint;
    n_events  bigint;
BEGIN
    -- 미해소 건은 오래돼도 지우지 않는다(아직 해소되지 않은 문제).
    DELETE FROM core.tbl_event_action ea
     USING core.tbl_event e
     WHERE ea.event_id = e.event_id
       AND e.occurred_at < cutoff
       AND e.cleared_at IS NOT NULL;
    GET DIAGNOSTICS n_actions = ROW_COUNT;

    DELETE FROM core.tbl_event
     WHERE occurred_at < cutoff
       AND cleared_at IS NOT NULL;
    GET DIAGNOSTICS n_events = ROW_COUNT;

    RETURN QUERY SELECT n_actions, n_events;
END $$;

-- C-4. 확인
SELECT column_name FROM information_schema.columns
 WHERE table_schema = 'core' AND table_name = 'tbl_event'
   AND column_name IN ('active', 'created_at', 'updated_at', 'condition_kind', 'legacy_alarm_id');
-- → 0행이면 완료


-- ────────────────────────────────────────────────────────────────────────────
-- [D] 구 계보 테이블 정리 — 코드 참조 0건. 행 수 확인 후 실행 (언제든 가능, 배포와 무관)
-- ────────────────────────────────────────────────────────────────────────────
SELECT 'tbl_event_instance' t, count(*) FROM core.tbl_event_instance
UNION ALL SELECT 'tbl_alarm_history',        count(*) FROM core.tbl_alarm_history
UNION ALL SELECT 'tbl_alarm_policy',         count(*) FROM core.tbl_alarm_policy
UNION ALL SELECT 'tbl_alarm_policy_level',   count(*) FROM core.tbl_alarm_policy_level
UNION ALL SELECT 'tbl_event_rule_legacy',    count(*) FROM core.tbl_event_rule_legacy_20260904;
-- 보수적으로 가려면 DROP 대신 RENAME ... TO xxx_legacy_20261001 로 비켜 두었다가 나중에 지운다.
-- DROP TABLE IF EXISTS core.tbl_event_instance;
-- DROP TABLE IF EXISTS core.tbl_alarm_history;
-- DROP TABLE IF EXISTS core.tbl_alarm_policy_level;
-- DROP TABLE IF EXISTS core.tbl_alarm_policy;
-- DROP TABLE IF EXISTS core.tbl_event_rule_legacy_20260904;


-- ────────────────────────────────────────────────────────────────────────────
-- 롤백 ([C] 실행 후 기준. 코드도 같이 되돌려야 한다)
-- ────────────────────────────────────────────────────────────────────────────
-- ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS active boolean NOT NULL DEFAULT true;
-- UPDATE core.tbl_event SET active = (cleared_at IS NULL);
-- ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS created_at timestamptz;
-- ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS updated_at timestamptz;
-- UPDATE core.tbl_event SET created_at = occurred_at, updated_at = greatest(occurred_at, cleared_at, acked_at);
-- CREATE UNIQUE INDEX IF NOT EXISTS uk_event_active ON core.tbl_event (rule_id, device_id, point_id) WHERE active;
-- -- condition_kind / legacy_alarm_id 값은 복구되지 않는다(과거 이력 정보).
-- ────────────────────────────────────────────────────────────────────────────
