-- outputs JSONB 채널 키 통일: "notify" → "popup"
--
-- 실행 순서: 2026-09-04-event-domain-restructure.sql → **이 SQL** → 새 코드(BE+FE) 배포
--
-- 왜 필요한가
--   서버 OutputSpec 의 필드명이 notify → popup 으로 바뀌었다(NotificationChannel.POPUP 과 이름 일치).
--   서버는 @JsonAlias("notify") 로 옛 키도 읽어주지만 **쓸 때는 항상 popup 으로 쓴다.**
--   그래서 그냥 두면 옛 규칙은 notify, 새로 저장한 규칙은 popup 으로 데이터가 섞인다.
--   더 중요한 건 관리자 화면이다 — 새 프론트는 popup 만 읽으므로, notify 로 저장된 기존 규칙을
--   열면 알림 토글이 OFF 로 보이고 그대로 저장하면 **팝업 채널이 실제로 꺼진다(설정 유실).**
--
-- 대상: 신규 테이블만. 원본 tbl_alarm_policy_level / tbl_alarm_history 는 건드리지 않는다.
--
-- ※ jsonb_exists(x,'k') 는 `x ? 'k'` 와 같다. 일부 JDBC 클라이언트(DBeaver 등)가 `?` 를
--   바인드 파라미터로 오해하므로 함수 형태를 쓴다.

BEGIN;

-- ─────────────────────────────────────────────────────────────
-- 1) 규칙 레벨 (필수) — 화면이 읽고 쓰는 설정 정본
-- ─────────────────────────────────────────────────────────────
-- 1-a. notify 만 있는 행: 값을 popup 으로 옮긴다.
UPDATE core.tbl_event_rule_level
   SET outputs = (outputs - 'notify') || jsonb_build_object('popup', outputs -> 'notify'),
       updated_at = now()
 WHERE outputs IS NOT NULL
   AND jsonb_exists(outputs, 'notify')
   AND NOT jsonb_exists(outputs, 'popup');

-- 1-b. 둘 다 있는 행(과도기에 섞여 저장된 경우): popup 을 정본으로 두고 notify 만 버린다.
UPDATE core.tbl_event_rule_level
   SET outputs = outputs - 'notify',
       updated_at = now()
 WHERE outputs IS NOT NULL
   AND jsonb_exists(outputs, 'notify')
   AND jsonb_exists(outputs, 'popup');

-- ─────────────────────────────────────────────────────────────
-- 2) 이벤트 스냅샷 (권장) — 서버는 alias 로 읽어서 기능상 필수는 아니지만,
--    Unity 등 클라이언트가 outputs 를 직접 파싱할 수 있어 키를 통일해 둔다.
-- ─────────────────────────────────────────────────────────────
UPDATE core.tbl_event
   SET outputs = (outputs - 'notify') || jsonb_build_object('popup', outputs -> 'notify'),
       updated_at = now()
 WHERE outputs IS NOT NULL
   AND jsonb_exists(outputs, 'notify')
   AND NOT jsonb_exists(outputs, 'popup');

UPDATE core.tbl_event
   SET outputs = outputs - 'notify',
       updated_at = now()
 WHERE outputs IS NOT NULL
   AND jsonb_exists(outputs, 'notify')
   AND jsonb_exists(outputs, 'popup');

COMMIT;

-- ═════════════════════════════════════════════════════════════
-- 검증 — 둘 다 0 이어야 한다
-- ═════════════════════════════════════════════════════════════
--   SELECT count(*) AS rule_level_notify_left FROM core.tbl_event_rule_level
--    WHERE outputs IS NOT NULL AND jsonb_exists(outputs, 'notify');
--   SELECT count(*) AS event_notify_left FROM core.tbl_event
--    WHERE outputs IS NOT NULL AND jsonb_exists(outputs, 'notify');
--
-- 변환 결과 눈으로 확인
--   SELECT level_id, rule_id, level, outputs FROM core.tbl_event_rule_level
--    WHERE outputs IS NOT NULL ORDER BY rule_id, display_order;

-- ═════════════════════════════════════════════════════════════
-- 롤백 (popup → notify 되돌리기)
-- ═════════════════════════════════════════════════════════════
--   BEGIN;
--   UPDATE core.tbl_event_rule_level
--      SET outputs = (outputs - 'popup') || jsonb_build_object('notify', outputs -> 'popup')
--    WHERE outputs IS NOT NULL AND jsonb_exists(outputs, 'popup');
--   UPDATE core.tbl_event
--      SET outputs = (outputs - 'popup') || jsonb_build_object('notify', outputs -> 'popup')
--    WHERE outputs IS NOT NULL AND jsonb_exists(outputs, 'popup');
--   COMMIT;
