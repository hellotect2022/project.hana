-- ============================================================================
-- 2026-10-07  모의 이벤트(SOP 시나리오 훈련) — 규칙·이벤트 분리 컬럼 + 유니크 인덱스 분리
--
-- Unity 가 Ctrl+E 훈련 메뉴에서 시나리오(모의 전용 규칙의 event_code, SCENARIO_…)를 고르고 장비를 찍으면
-- digitaltwin REST(/api/event/simulate) 가 tbl_event 에 simulated=true 행을 직접 만들고, 확인(ack)도 REST 로 받는다.
--   · tbl_event_rule.simulated : 모의 전용 규칙. event 서버 규칙 캐시가 싣지 않아 실제 값 평가에 절대 걸리지 않는다
--   · tbl_event.simulated      : 모의 이벤트 행. event 서버 복원·재동기화가 읽지 않아 활성맵에 오르지 않는다
--                                → 실제 값이 들어와도 모의가 꺼지지 않고, 훈련 중 진짜 화재는 별도 행으로 정상 발생
--   · 유니크 인덱스를 실제/모의로 나눠 서로 INSERT 를 막지 않게 한다
--
-- ⚠ 코드 배포 **전** 실행. event 서버 쿼리와 digitaltwin 엔티티가 simulated 컬럼을 참조하므로 없으면 기동 실패.
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================

-- 1. 규칙
ALTER TABLE core.tbl_event_rule ADD COLUMN IF NOT EXISTS simulated boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN core.tbl_event_rule.simulated IS '모의 시나리오 전용(SOP 훈련) 규칙. true 면 event 서버 평가 인덱스에 싣지 않고, Unity 훈련 메뉴(event_code=SCENARIO_…)와 모의 API 만 쓴다. 2026-10-07';

-- 2. 이벤트
ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS simulated    boolean NOT NULL DEFAULT false;
ALTER TABLE core.tbl_event ADD COLUMN IF NOT EXISTS simulated_by bigint;
COMMENT ON COLUMN core.tbl_event.simulated    IS '모의 이벤트(SOP 시나리오 훈련) 여부. true 면 digitaltwin REST 가 만든 행이며 event 서버 활성맵·평가 대상이 아니다. 2026-10-07';
COMMENT ON COLUMN core.tbl_event.simulated_by IS '모의 이벤트를 띄운 사용자 id(tbl_user.user_id 소프트 참조). simulated=false 면 NULL';

-- 3. 활성 유니크 인덱스를 실제/모의로 분리
--    실제: 같은 규칙+장비+포인트의 열린 행은 1건 (모의 행 제외 — event 서버 INSERT 의 ON CONFLICT 대상)
--    모의: 같은 키의 열린 모의 행은 1건 (같은 장비 두 번 클릭 → digitaltwin 이 기존 id 반환)
DROP INDEX IF EXISTS core.uk_event_open;
CREATE UNIQUE INDEX uk_event_open
    ON core.tbl_event (rule_id, device_id, point_id) WHERE cleared_at IS NULL AND NOT simulated;
CREATE UNIQUE INDEX IF NOT EXISTS uk_event_sim_open
    ON core.tbl_event (rule_id, device_id, point_id) WHERE cleared_at IS NULL AND simulated;

-- 4. 확인
SELECT indexname, indexdef FROM pg_indexes
 WHERE schemaname = 'core' AND tablename = 'tbl_event' AND indexname IN ('uk_event_open', 'uk_event_sim_open');
-- → 2행. uk_event_open 의 WHERE 에 "NOT simulated" 가 보여야 한다.
SELECT table_name, column_name, data_type, is_nullable, column_default FROM information_schema.columns
 WHERE table_schema = 'core' AND table_name IN ('tbl_event', 'tbl_event_rule') AND column_name IN ('simulated', 'simulated_by')
 ORDER BY 1, 2;
-- → tbl_event.simulated boolean NO false / tbl_event.simulated_by bigint YES / tbl_event_rule.simulated boolean NO false

-- ⚠ event 서버 EventWriter 의 INSERT 는 ON CONFLICT (rule_id, device_id, point_id) WHERE cleared_at IS NULL AND NOT simulated 를 쓴다.
--    PostgreSQL 은 ON CONFLICT 의 WHERE 가 인덱스 술어와 같아야 인덱스를 찾으므로, 이 스크립트와 event 서버는 같은 배포에 묶는다.
--    구 event 서버 + 새 인덱스, 또는 새 event 서버 + 구 인덱스 조합은 42P10("bad SQL grammar") 으로 INSERT 가 전부 실패한다.
