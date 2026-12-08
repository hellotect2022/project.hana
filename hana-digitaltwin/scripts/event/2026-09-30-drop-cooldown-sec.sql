-- ============================================================================
-- 2026-09-30  tbl_event_rule.cooldown_sec 컬럼 삭제
--
-- 배경  Active 축(같은 규칙+포인트에 활성 이벤트가 있으면 재발생 억제)이 중복을 구조적으로 막아
--       시간 기반 쿨다운은 평가기(hana-event)가 읽지 않는 사문 컬럼이었다.
--       2026-09-30 에 엔티티(EventRule)·DTO·관리 화면에서 필드를 제거했다.
--
-- ⚠ 배포 순서  이 SQL 을 **코드 배포보다 먼저** 실행한다.
--       엔티티에서 필드를 지우면 JPA INSERT 가 이 컬럼을 채우지 않는데, 컬럼이 NOT NULL 이고
--       DEFAULT 가 없으면 규칙 생성이 즉시 실패한다. ddl-auto=update 는 컬럼을 지우지 않는다.
--
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================

-- 0-a. 컬럼 정의 확인 — is_nullable=NO 이고 column_default 가 비어 있으면 "코드 먼저 배포 시 INSERT 실패" 가 확정이다
SELECT column_name, data_type, is_nullable, column_default
  FROM information_schema.columns
 WHERE table_schema = 'core' AND table_name = 'tbl_event_rule' AND column_name = 'cooldown_sec';

-- 0-b. 미리보기 — 0 이 아닌 값이 있는 규칙 수(어차피 미사용이라 잃어도 무방하지만 확인은 한다)
SELECT count(*) FILTER (WHERE cooldown_sec <> 0) AS nonzero_rules,
       count(*)                                  AS total_rules
  FROM core.tbl_event_rule;

-- 1. 삭제 (멱등)
ALTER TABLE core.tbl_event_rule DROP COLUMN IF EXISTS cooldown_sec;

-- 2. 확인
SELECT column_name FROM information_schema.columns
 WHERE table_schema = 'core' AND table_name = 'tbl_event_rule' AND column_name = 'cooldown_sec';
-- → 0행이면 완료

-- ----------------------------------------------------------------------------
-- 롤백 (값은 복구되지 않는다 — 미사용 컬럼이라 0 으로 재생성. 코드도 같이 되돌려야 한다)
-- ALTER TABLE core.tbl_event_rule ADD COLUMN IF NOT EXISTS cooldown_sec integer NOT NULL DEFAULT 0;
-- COMMENT ON COLUMN core.tbl_event_rule.cooldown_sec IS '(미사용) 구 재발생 억제 시간';
-- ----------------------------------------------------------------------------
