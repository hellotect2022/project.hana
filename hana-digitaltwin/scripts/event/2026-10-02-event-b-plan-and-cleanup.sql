-- ============================================================================
-- 2026-10-02  이벤트 B안(확인 기준 알람) 컬럼 추가 + 그동안 미뤄 둔 불필요 컬럼·테이블 정리 (통합본)
--
-- 이 파일 하나로 끝낸다. 앞선 개별 스크립트(cooldown, operator-eq 2단계, columns-cleanup [C], suppress-mode) 의
-- "남은 삭제" 를 전부 모았다. 이미 돌린 문장은 멱등이라 다시 돌아도 무해하다.
--
-- ⚠ 두 단계. [1] 은 코드 배포 **전**, [2] 는 코드 배포 **후** (구코드가 완전히 내려간 뒤).
--   [1] 새 컬럼 추가·전환 — 신코드가 읽고 쓰는 것. 없으면 기동/INSERT 실패
--   [2] 삭제 — 구코드가 아직 쓰는 것. 먼저 지우면 구코드가 죽는다
--
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================


-- ────────────────────────────────────────────────────────────────────────────
-- [1] 코드 배포 전 (event · digitaltwin 둘 다)
-- ────────────────────────────────────────────────────────────────────────────

-- 1-1. B안 컬럼: 성립 횟수 · 마지막 성립 시각
ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS occurrence_count integer NOT NULL DEFAULT 1;
ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS last_occurred_at timestamptz;
UPDATE core.tbl_event SET last_occurred_at = occurred_at WHERE last_occurred_at IS NULL;
COMMENT ON COLUMN core.tbl_event.occurrence_count IS '성립 횟수. 최초 1, 해소·미확인 상태에서 재성립할 때마다 +1(같은 행 재활성). 2026-10-02';
COMMENT ON COLUMN core.tbl_event.last_occurred_at IS '마지막 성립 시각. 최초=occurred_at, 재활성마다 갱신. 2026-10-02';

-- 1-2. 이벤트 코드 (이미 돌렸으면 no-op)
ALTER TABLE core.tbl_event_rule ADD COLUMN IF NOT EXISTS event_code varchar(50);
ALTER TABLE core.tbl_event      ADD COLUMN IF NOT EXISTS event_code varchar(50);

-- 1-3. 알람 종류: WHILE_ACTIVE 삭제(enum 에서 제거됨 — DB 에 남으면 digitaltwin 규칙 조회가 깨진다)
UPDATE core.tbl_event_rule SET suppress_mode = 'UNTIL_ACKED', updated_at = now() WHERE suppress_mode = 'WHILE_ACTIVE';
ALTER TABLE core.tbl_event_rule ALTER COLUMN suppress_mode SET DEFAULT 'UNTIL_ACKED';

-- 1-4. 레벨별 매칭값 (operator-eq 1단계. 이미 돌렸으면 no-op)
ALTER TABLE core.tbl_event_rule_level ADD COLUMN IF NOT EXISTS trigger_value varchar(255);
UPDATE core.tbl_event_rule_level l
   SET trigger_value = r.trigger_value
  FROM core.tbl_event_rule r
 WHERE l.rule_id = r.rule_id AND r.condition_kind = 'TOGGLE' AND r.trigger_value IS NOT NULL AND l.trigger_value IS NULL
   AND l.level_id = (SELECT l2.level_id FROM core.tbl_event_rule_level l2 WHERE l2.rule_id = r.rule_id
                     ORDER BY CASE l2.level WHEN 'CRITICAL' THEN 3 WHEN 'WARNING' THEN 2 WHEN 'CAUTION' THEN 1 ELSE 0 END DESC,
                              l2.display_order DESC LIMIT 1);
UPDATE core.tbl_event_rule SET operator = 'EQ', updated_at = now()
 WHERE condition_kind = 'TOGGLE' AND (operator IS NULL OR operator <> 'EQ');

-- 1-5. 활성 판정 인덱스 (columns-cleanup [A]. 이미 돌렸으면 no-op)
CREATE UNIQUE INDEX IF NOT EXISTS uk_event_open
    ON core.tbl_event (rule_id, device_id, point_id) WHERE cleared_at IS NULL;
ALTER TABLE core.tbl_event ALTER COLUMN active     DROP NOT NULL;
ALTER TABLE core.tbl_event ALTER COLUMN active     DROP DEFAULT;
ALTER TABLE core.tbl_event ALTER COLUMN created_at DROP NOT NULL;
ALTER TABLE core.tbl_event ALTER COLUMN updated_at DROP NOT NULL;

-- 1-5b. 사건형(NONE) 이벤트 자동 완료 — 발행과 동시에 acked_at=occurred_at, acked_by NULL(시스템). 2026-10-02 결정.
--       신코드는 INSERT 때 넣는다. 이미 쌓인 사건형 행(물리버튼)은 여기서 한 번 채운다.
UPDATE core.tbl_event e
   SET acked_at = e.occurred_at
  FROM core.tbl_event_rule r
 WHERE r.rule_id = e.rule_id AND r.suppress_mode = 'NONE' AND e.acked_at IS NULL;

-- 1-5c. 확인 = 종료 (2026-10-02 결정). 확인됐는데 아직 안 닫힌 행(활성·확인됨)을 확인 시각으로 닫는다.
--       신코드는 ACK 때 cleared_at 을 같이 채우므로 이후엔 생기지 않는다. 기존 행만 여기서 정리.
UPDATE core.tbl_event SET cleared_at = acked_at WHERE acked_at IS NOT NULL AND cleared_at IS NULL;

-- 1-6. (선택·권장) 과거 "해소됐지만 미확인" 이벤트 일괄 마감
--   B안에서는 미확인 이벤트가 재기동 복원 대상이 되어 같은 규칙+포인트의 새 발생을 억제한다.
--   확인 기능이 없던 시절의 해소 이벤트가 그대로 미확인이면 과거 알람이 현재 알람을 막는다.
--   컷오버 시점 이전에 해소된 미확인 건은 "시스템 마감" 으로 닫는다 (acked_by NULL = 사람이 아님).
--   실행 전 미리보기:
-- SELECT count(*) FROM core.tbl_event WHERE cleared_at IS NOT NULL AND acked_at IS NULL AND cleared_at < now();
-- UPDATE core.tbl_event SET acked_at = cleared_at
--  WHERE cleared_at IS NOT NULL AND acked_at IS NULL AND cleared_at < '2026-10-02 00:00+09';

-- 1-7. 확인
SELECT column_name FROM information_schema.columns
 WHERE table_schema = 'core' AND table_name = 'tbl_event'
   AND column_name IN ('occurrence_count', 'last_occurred_at', 'event_code');       -- → 3행
SELECT suppress_mode, count(*) FROM core.tbl_event_rule GROUP BY 1;                    -- → WHILE_ACTIVE 0
SELECT indexname FROM pg_indexes WHERE schemaname='core' AND tablename='tbl_event'
   AND indexname = 'uk_event_open';                                                     -- → 1행


-- ────────────────────────────────────────────────────────────────────────────
-- [2] 코드 배포 후 — 불필요 컬럼·인덱스·테이블 삭제 (구코드가 완전히 내려간 뒤)
-- ────────────────────────────────────────────────────────────────────────────

-- 2-0. 전제 확인: 신코드가 돌고 있으면 최근 행의 active 가 NULL 이다(신코드는 active 를 안 쓴다).
--      이 쿼리가 0 이 아니면(최근 1시간 내 active 가 채워진 행이 있으면) 아직 구코드가 떠 있는 것 — 멈춘다.
SELECT count(*) AS old_code_still_writing
  FROM core.tbl_event
 WHERE occurred_at > now() - interval '1 hour' AND active IS NOT NULL;

-- 2-1. tbl_event
DROP INDEX IF EXISTS core.uk_event_active;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS active;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS created_at;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS updated_at;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS condition_kind;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS legacy_alarm_id;

-- 2-2. tbl_event_rule
ALTER TABLE core.tbl_event_rule DROP COLUMN IF EXISTS condition_kind;
ALTER TABLE core.tbl_event_rule DROP COLUMN IF EXISTS trigger_value;
ALTER TABLE core.tbl_event_rule DROP COLUMN IF EXISTS cooldown_sec;

-- 2-3. 채널별 액션 테이블 폐기 (2026-10-02) — POPUP 행은 acked_at 과 중복, SOP 완료 보고는 호출처 없음.
--      코드(EventActionWriter / EventAction / /actions API / ActionStatus)는 같이 삭제됨.
DROP TABLE IF EXISTS core.tbl_event_action;

-- 2-4. 보관 정책 함수 — 미확인 건은 오래돼도 지우지 않는다(확인이 종료이므로). 반환 시그니처가 바뀌어 DROP 후 재생성.
DROP FUNCTION IF EXISTS core.purge_events(int);
CREATE FUNCTION core.purge_events(retain_months int DEFAULT 2)
RETURNS bigint
LANGUAGE plpgsql AS $$
DECLARE
    cutoff timestamptz := now() - make_interval(months => retain_months);
    n_events bigint;
BEGIN
    DELETE FROM core.tbl_event WHERE occurred_at < cutoff AND acked_at IS NOT NULL;
    GET DIAGNOSTICS n_events = ROW_COUNT;
    RETURN n_events;
END $$;
-- 수동 실행 예: SELECT core.purge_events(2);

-- 2-5. 구 계보 테이블 (코드 참조 0건). 행 수 보고 지운다
SELECT 'tbl_event_instance' t, count(*) FROM core.tbl_event_instance
UNION ALL SELECT 'tbl_alarm_history',       count(*) FROM core.tbl_alarm_history
UNION ALL SELECT 'tbl_alarm_policy',        count(*) FROM core.tbl_alarm_policy
UNION ALL SELECT 'tbl_alarm_policy_level',  count(*) FROM core.tbl_alarm_policy_level
UNION ALL SELECT 'tbl_event_rule_legacy',   count(*) FROM core.tbl_event_rule_legacy_20260904;
DROP TABLE IF EXISTS core.tbl_event_instance;
DROP TABLE IF EXISTS core.tbl_alarm_history;
DROP TABLE IF EXISTS core.tbl_alarm_policy_level;
DROP TABLE IF EXISTS core.tbl_alarm_policy;
DROP TABLE IF EXISTS core.tbl_event_rule_legacy_20260904;

-- 2-6. 확인 → 0행이면 완료
SELECT table_name, column_name FROM information_schema.columns
 WHERE table_schema = 'core'
   AND ((table_name = 'tbl_event'      AND column_name IN ('active','created_at','updated_at','condition_kind','legacy_alarm_id'))
     OR (table_name = 'tbl_event_rule' AND column_name IN ('condition_kind','trigger_value','cooldown_sec')));


-- ────────────────────────────────────────────────────────────────────────────
-- 남겨 두는 것 (결정 보류)
--   tbl_event.scope, point_type        정보가치 낮음 — 삭제 가능하나 코드 수정 선행
--   tbl_event_rule.sustain_sec         화면에서만 제거. 엔진 유지(항상 0)
--   tbl_event_rule_level.display_order 심각도 순서와 중복 — 선택
-- ────────────────────────────────────────────────────────────────────────────
