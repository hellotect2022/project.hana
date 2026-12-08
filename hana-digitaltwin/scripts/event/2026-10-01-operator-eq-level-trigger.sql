-- ============================================================================
-- 2026-10-01  이벤트 규칙 판정 방식 단일화 — condition_kind 폐기, operator 에 EQ 추가,
--             trigger_value 를 규칙 → 레벨로 이동
--
-- 배경  규칙은 condition_kind(THRESHOLD/TOGGLE) 와 operator 두 축을 들고 있었고, TOGGLE 은
--       규칙 단위 trigger_value 하나를 on/off 로 정규화해 비교했다(gateway 가 보내는 "1.0" 도
--       문자열 상태값 "ok" 도 못 맞춤). 이제 판정 방식은 operator 하나로 정한다:
--         GTE/LTE/GT/LT → 레벨별 threshold_value 비교 (기존과 동일)
--         EQ            → 레벨별 trigger_value(쉼표 집합, "2,3") 일치. 숫자는 수치 동등(3 = 3.0),
--                         문자열은 trim + 대소문자 무시
--
-- ⚠ 2단계로 나눠 실행한다 — "추가" 와 "삭제" 가 같이 있어 한 번에 못 한다.
--   [1단계] 코드 배포 **전**  : 레벨 컬럼 추가 + 백필 + operator 보정 + 구 컬럼 nullable
--                              → 구코드·신코드 모두 동작. 신코드 INSERT 가 구 컬럼을 안 채워도 실패하지 않는다.
--   [2단계] 코드 배포 **후**  : 구 컬럼 drop (아래 주석 블록). 구코드가 더 이상 안 뜰 때만.
--   ddl-auto=update 는 컬럼을 추가만 하고 지우지 않으므로 2단계는 반드시 수동이다.
--
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================


-- ────────────────────────────────────────────────────────────────────────────
-- [1단계] 코드 배포 전
-- ────────────────────────────────────────────────────────────────────────────

-- 0-a. 현황 — 종류별 규칙 수. TOGGLE 행이 백필 대상이다
SELECT condition_kind, operator, count(*) AS rules
  FROM core.tbl_event_rule
 GROUP BY condition_kind, operator
 ORDER BY condition_kind, operator;

-- 0-b. 미리보기 — TOGGLE 규칙과 그 레벨. trigger_value 가 어느 레벨로 갈지(최고 심각도 1개) 눈으로 확인
SELECT r.rule_id, r.rule_name, r.trigger_value AS rule_trigger, r.operator,
       l.level_id, l.level, l.display_order
  FROM core.tbl_event_rule r
  JOIN core.tbl_event_rule_level l ON l.rule_id = r.rule_id
 WHERE r.condition_kind = 'TOGGLE'
 ORDER BY r.rule_id, l.display_order;

-- 0-c. 구 컬럼 정의 — is_nullable=NO 면 아래 4 단계가 필수다(신코드 INSERT 가 이 컬럼을 안 채운다)
SELECT table_name, column_name, is_nullable, column_default
  FROM information_schema.columns
 WHERE table_schema = 'core'
   AND ((table_name = 'tbl_event_rule' AND column_name IN ('condition_kind', 'trigger_value', 'operator'))
     OR (table_name = 'tbl_event'      AND column_name = 'condition_kind'))
 ORDER BY table_name, column_name;

-- 1. 레벨에 매칭값 컬럼 추가 (멱등)
ALTER TABLE core.tbl_event_rule_level ADD COLUMN IF NOT EXISTS trigger_value varchar(255);
COMMENT ON COLUMN core.tbl_event_rule_level.trigger_value IS
  '이 등급의 매칭값(일치 연산자 EQ 전용). 쉼표로 여러 값(예 2,3). 포인트 값이 그중 하나와 같으면 성립 — 숫자는 수치 동등, 문자열은 대소문자 무시. 비교 연산자면 null';

-- 2. 백필 — 구 TOGGLE 규칙의 trigger_value 를 그 규칙의 **최고 심각도 레벨 1개**에 복사한다.
--    구 평가기는 "일치하면 최고 심각도 레벨 채택" 이었으므로 이 배치가 동작을 그대로 보존한다.
--    (멱등: 이미 값이 있는 레벨은 건너뛴다)
UPDATE core.tbl_event_rule_level l
   SET trigger_value = r.trigger_value
  FROM core.tbl_event_rule r
 WHERE l.rule_id = r.rule_id
   AND r.condition_kind = 'TOGGLE'
   AND r.trigger_value IS NOT NULL
   AND l.trigger_value IS NULL
   AND l.level_id = (
         SELECT l2.level_id
           FROM core.tbl_event_rule_level l2
          WHERE l2.rule_id = r.rule_id
          ORDER BY CASE l2.level WHEN 'CRITICAL' THEN 3 WHEN 'WARNING' THEN 2 WHEN 'CAUTION' THEN 1 ELSE 0 END DESC,
                   l2.display_order DESC
          LIMIT 1);

-- 3. operator 보정 — TOGGLE 규칙은 EQ 로. (구 TOGGLE 은 operator 가 NULL 이었다)
UPDATE core.tbl_event_rule
   SET operator = 'EQ', updated_at = now()
 WHERE condition_kind = 'TOGGLE'
   AND (operator IS NULL OR operator <> 'EQ');

-- 4. 구 컬럼을 nullable 로 — 신코드가 안 채워도 INSERT 가 살아야 한다. 이미 nullable 이면 no-op.
ALTER TABLE core.tbl_event_rule ALTER COLUMN condition_kind DROP NOT NULL;
ALTER TABLE core.tbl_event_rule ALTER COLUMN trigger_value  DROP NOT NULL;
ALTER TABLE core.tbl_event      ALTER COLUMN condition_kind DROP NOT NULL;
COMMENT ON COLUMN core.tbl_event.condition_kind IS
  '판정 방식 스냅샷(THRESHOLD/TOGGLE). 2026-10-01 폐기 — 이후 발생분은 null, operator 로 판별. 과거 이력용으로만 유지';

-- 5. 확인
--   (a) operator 가 비어 있는 규칙이 0 이어야 한다(신코드는 operator 없는 규칙을 skip 한다)
SELECT count(*) AS rules_without_operator FROM core.tbl_event_rule WHERE operator IS NULL;
--   (b) EQ 규칙은 레벨 중 하나 이상에 trigger_value 가 있어야 한다 → 0 행이어야 정상
SELECT r.rule_id, r.rule_name
  FROM core.tbl_event_rule r
 WHERE r.operator = 'EQ'
   AND NOT EXISTS (SELECT 1 FROM core.tbl_event_rule_level l
                    WHERE l.rule_id = r.rule_id AND l.trigger_value IS NOT NULL);
--   (c) 비교 규칙은 레벨 중 하나 이상에 threshold_value 가 있어야 한다 → 0 행이어야 정상
SELECT r.rule_id, r.rule_name, r.operator
  FROM core.tbl_event_rule r
 WHERE r.operator <> 'EQ'
   AND NOT EXISTS (SELECT 1 FROM core.tbl_event_rule_level l
                    WHERE l.rule_id = r.rule_id AND l.threshold_value IS NOT NULL);


-- ────────────────────────────────────────────────────────────────────────────
-- [2단계] 코드 배포 후 — 구코드가 완전히 내려간 뒤에만. 주석을 풀어 실행한다.
-- ────────────────────────────────────────────────────────────────────────────
-- ALTER TABLE core.tbl_event_rule DROP COLUMN IF EXISTS condition_kind;
-- ALTER TABLE core.tbl_event_rule DROP COLUMN IF EXISTS trigger_value;
-- -- tbl_event.condition_kind 는 과거 이력 조회용으로 남긴다(삭제하지 않음).
--
-- 확인:
-- SELECT column_name FROM information_schema.columns
--  WHERE table_schema = 'core' AND table_name = 'tbl_event_rule'
--    AND column_name IN ('condition_kind', 'trigger_value');   -- → 0행이면 완료


-- ────────────────────────────────────────────────────────────────────────────
-- 롤백 (1단계만 실행한 상태 기준. 코드도 같이 되돌려야 한다)
-- ────────────────────────────────────────────────────────────────────────────
-- UPDATE core.tbl_event_rule r
--    SET condition_kind = 'TOGGLE', operator = NULL,
--        trigger_value = (SELECT l.trigger_value FROM core.tbl_event_rule_level l
--                          WHERE l.rule_id = r.rule_id AND l.trigger_value IS NOT NULL LIMIT 1)
--  WHERE r.operator = 'EQ';
-- UPDATE core.tbl_event_rule SET condition_kind = 'THRESHOLD' WHERE condition_kind IS NULL;
-- ALTER TABLE core.tbl_event_rule_level DROP COLUMN IF EXISTS trigger_value;
-- -- NOT NULL 은 원래 제약이 있었던 경우에만 되돌린다(0-c 결과 참고):
-- -- ALTER TABLE core.tbl_event_rule ALTER COLUMN condition_kind SET NOT NULL;
-- ────────────────────────────────────────────────────────────────────────────
