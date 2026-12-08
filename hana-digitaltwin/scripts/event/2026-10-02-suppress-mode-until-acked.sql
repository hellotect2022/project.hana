-- ============================================================================
-- 2026-10-02  알람 종류 단순화 — WHILE_ACTIVE 폐기, 기본값 UNTIL_ACKED (기획 결정)
--
-- 배경  시간(지속 시간)·"성립 중에만 억제" 개념을 버리고 두 가지로만 운영한다.
--         UNTIL_ACKED  상태형(기본). 첫 발생 후 관제자 확인(ack) 전까지 억제. 확인 전 재성립은 같은 이벤트 재활성.
--         NONE         사건형(접점·버튼). 메시지 1건 = 이벤트 1건.
--       WHILE_ACTIVE 로 저장된 기존 규칙은 전부 UNTIL_ACKED 로 바꾼다. enum 값은 코드에 남아 있어 역직렬화는 안전하다.
--       sustain_sec 은 화면에서만 제거(항상 0 으로 저장). 컬럼·엔진은 유지한다 — 되돌리기 쉽게.
--
-- ⚠ 순서  **digitaltwin 배포 전 필수.** 코드에서 enum 값 WHILE_ACTIVE 를 삭제했으므로, DB 에 그 값이 남아 있으면
--         신코드가 tbl_event_rule 을 읽는 순간(EnumType.STRING) 변환 예외로 규칙 조회·수정이 전부 실패한다. 멱등.
-- 대상  PostgreSQL hdt / schema core
-- ============================================================================

-- 0. 현황
SELECT suppress_mode, count(*) FROM core.tbl_event_rule GROUP BY suppress_mode;

-- 1. 전환
UPDATE core.tbl_event_rule
   SET suppress_mode = 'UNTIL_ACKED', updated_at = now()
 WHERE suppress_mode = 'WHILE_ACTIVE';

-- 2. 기본값 (JPA 가 기본값을 넣지만 SQL 로 직접 INSERT 할 때를 위해)
ALTER TABLE core.tbl_event_rule ALTER COLUMN suppress_mode SET DEFAULT 'UNTIL_ACKED';

-- 3. (선택) 지속 시간 초기화 — 화면에서 더 이상 못 보니 남아 있는 값이 혼란을 주지 않게
-- UPDATE core.tbl_event_rule SET sustain_sec = 0 WHERE sustain_sec <> 0;

-- 4. 확인 → WHILE_ACTIVE 0행
SELECT suppress_mode, count(*) FROM core.tbl_event_rule GROUP BY suppress_mode;

-- 롤백 (어느 규칙이 WHILE_ACTIVE 였는지는 복구되지 않는다)
-- ALTER TABLE core.tbl_event_rule ALTER COLUMN suppress_mode SET DEFAULT 'WHILE_ACTIVE';
