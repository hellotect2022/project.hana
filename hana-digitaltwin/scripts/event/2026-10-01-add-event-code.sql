-- ============================================================================
-- 2026-10-01  event_code 추가 — 클라이언트(Unity/웹)가 이벤트 종류를 분기하는 코드
--
--   tbl_event_rule.event_code  규칙에서 입력(관리 화면 ② 기본 정보). 예 WC_CLEAN, FIRE_DETECT. 대문자 저장.
--   tbl_event.event_code       발생 시점 스냅샷. 웹소켓 봉투 eventType 으로 나간 값.
--
-- 웹소켓 봉투 변경(hana-event):
--   발생  eventType = event_code (없으면 "EVENT")
--   해소  eventType = event_code + "_CLEAR" (없으면 "EVENT_CLEAR")
--   본문 event.eventCode / clear.eventCode 에도 같은 값이 실린다.
--
-- ⚠ 순서  이 SQL 을 **hana-event 배포 전** 에 실행한다. event 의 INSERT 가 event_code 컬럼을 쓴다.
--         digitaltwin 은 ddl-auto=update 라 기동 시 알아서 추가하지만, event 가 먼저 뜨면 컬럼이 없어 INSERT 가 실패한다.
--         (멱등 — digitaltwin 이 먼저 만들어 뒀어도 무해)
--
-- 대상  PostgreSQL hdt / schema core
-- ============================================================================

ALTER TABLE core.tbl_event_rule ADD COLUMN IF NOT EXISTS event_code varchar(50);
COMMENT ON COLUMN core.tbl_event_rule.event_code IS
  '이벤트 코드(클라이언트 분기용, 예 WC_CLEAN). 발생 시 tbl_event.event_code 로 복사되고 웹소켓 eventType 으로 나간다. 비어 있으면 EVENT';

ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS event_code varchar(50);
COMMENT ON COLUMN core.tbl_event.event_code IS
  '발생 시점의 규칙 event_code 스냅샷(클라이언트 분기용). 웹소켓 eventType 으로 나간 값. null 이면 EVENT 로 나갔다';

-- 확인
SELECT table_name, column_name, data_type, character_maximum_length
  FROM information_schema.columns
 WHERE table_schema = 'core' AND column_name = 'event_code'
 ORDER BY table_name;
-- → tbl_event, tbl_event_rule 2행

-- (선택) 기존 버튼 규칙에 코드 부여 예시 — 화면에서 해도 된다
-- UPDATE core.tbl_event_rule SET event_code = 'WC_CLEAN'   WHERE rule_name = '화장실-청소요청';
-- UPDATE core.tbl_event_rule SET event_code = 'WC_INSPECT' WHERE rule_name = '화장실-점검요청';

-- 롤백
-- ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS event_code;
-- ALTER TABLE core.tbl_event_rule DROP COLUMN IF EXISTS event_code;
