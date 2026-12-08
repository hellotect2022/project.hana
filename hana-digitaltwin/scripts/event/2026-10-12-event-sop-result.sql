-- ============================================================================
-- 2026-10-12  SOP 이벤트 확인 시 클릭 기록 스냅샷 저장 — tbl_event.sop_enabled / sop_result
--
-- SOP 를 끝까지 완료하는 순간 = 그 이벤트의 확인(ack). 클라이언트가 확인 메시지에 클릭 기록 전체(JSON)를 한 번에 실어 보내고,
-- 서버는 acked_at 을 찍는 같은 UPDATE 에서 sop_result 를 저장한다. 중간에 끊기면 아무것도 안 보내므로 남는 게 없다.
--   · sop_enabled : 발생 시점 outputs.sop.enabled 스냅샷. 확인 판별 근거(DB 정본 — 활성맵에 두지 않는다)
--   · sop_result  : 확인 때 받은 스냅샷(형식 자유, JSON 이면 무엇이든). 한 번 쓰면 끝
--   · SOP 이벤트는 sop_result 없이 확인할 수 없다(서버가 거절). SOP 가 아니면 보내도 버리고 확인만 한다.
--
-- ⚠ 코드 배포 **전** 실행. event 서버 INSERT·ACK 와 digitaltwin 엔티티가 두 컬럼을 참조하므로 없으면 기동/INSERT 실패.
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================

-- 1. 컬럼
ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS sop_enabled boolean NOT NULL DEFAULT false;
ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS sop_result  jsonb;
COMMENT ON COLUMN core.tbl_event.sop_enabled IS 'SOP 이벤트 여부(발생 시점 outputs.sop.enabled 스냅샷). true 면 확인(ack) 시 sop_result 가 필수. 2026-10-12';
COMMENT ON COLUMN core.tbl_event.sop_result  IS 'SOP 완료 시 클라이언트가 확인 메시지에 실어 보낸 클릭 기록 스냅샷(형식 자유). 확인과 같은 UPDATE 로 한 번 저장. 2026-10-12';

-- 2. 기존 행 채우기 — 발생 당시 outputs 스냅샷 기준
UPDATE core.tbl_event
   SET sop_enabled = true
 WHERE sop_enabled = false
   AND COALESCE((outputs -> 'sop' ->> 'enabled')::boolean, false);

-- 3. 확인
SELECT sop_enabled, (acked_at IS NULL) AS unacked, count(*) FROM core.tbl_event GROUP BY 1, 2 ORDER BY 1, 2;
-- ⚠ sop_enabled=true · unacked=true 인 행은 배포 뒤 스냅샷 없이 닫을 수 없다(서버가 거절).
--    테스트 잔재라면 배포 전에 아래로 직접 닫는다(실제 미확인 알람이면 돌리지 말 것):
-- UPDATE core.tbl_event SET acked_at = now(), cleared_at = COALESCE(cleared_at, now())
--  WHERE sop_enabled AND acked_at IS NULL;
