-- 이벤트 도메인 재구조화 — rule/event 네이밍 + uuid PK + Active 축 + 액션 로그 + 보관 2개월
-- 배포 전 1회 수동 실행. 실행 순서: 이 SQL → 새 코드 배포.
--
-- ★ 이 스크립트는 기존 테이블을 개명·변경하지 않는다. 다른 시스템이 아직
--   tbl_alarm_policy / tbl_alarm_policy_level / tbl_alarm_history 를 읽고 있을 수 있으므로
--   **구조를 복제한 새 테이블을 만들고 데이터를 복사**한다. 원본은 그대로 남는다.
--
--   원본(그대로 유지)                     신규(복제 + 변경)
--   core.tbl_alarm_policy         →       core.tbl_event_rule
--   core.tbl_alarm_policy_level   →       core.tbl_event_rule_level
--   core.tbl_alarm_history        →       core.tbl_event
--   (없음)                        →       core.tbl_event_action
--
--   복제에는 CREATE TABLE ... (LIKE 원본 ...) 을 쓴다. 원본의 컬럼/타입/NOT NULL/DEFAULT/주석을
--   그대로 가져오므로 이 스크립트가 원본 스키마를 추측하지 않는다.
--
-- ⚠ 컷오버 이후 원본 3개 테이블은 **더 이상 갱신되지 않는 스냅샷**이 된다.
--   새 코드는 신규 테이블만 읽고 쓴다. 규칙을 새로 수정하면 원본과 값이 갈라진다.
-- ⚠ ddl-auto 는 PK 타입/제약/인덱스를 소급 처리하지 못하므로 이 SQL 이 반드시 선행돼야 한다.

BEGIN;

-- ─────────────────────────────────────────────────────────────
-- 0) 이름 확보 — 구(舊) 계보 tbl_event_rule
--    신규 테이블이 이 이름을 써야 하므로 비켜준다. DROP 이 아니라 RENAME 이다(데이터 보존·되돌리기 가능).
--    ※ 제약/인덱스 이름은 테이블 RENAME 을 따라가지 않으므로(예: tbl_event_rule_pkey 가 그대로 남음)
--      아래에서 만드는 신규 제약·인덱스는 전부 pk_/uk_/idx_ 접두 고유명을 쓴다(이름 충돌 방지).
--    ※ tbl_event_instance 는 이 스크립트가 쓰지 않는 이름이라 손대지 않는다.
-- ─────────────────────────────────────────────────────────────
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
         WHERE n.nspname = 'core' AND c.relname = 'tbl_event_rule' AND c.relkind = 'r'
    ) THEN
        ALTER TABLE core.tbl_event_rule RENAME TO tbl_event_rule_legacy_20260904;
        RAISE NOTICE '구 tbl_event_rule → tbl_event_rule_legacy_20260904 로 비켜둠(데이터 보존)';
    END IF;
END $$;

-- ─────────────────────────────────────────────────────────────
-- 1) core.tbl_event_rule  ← core.tbl_alarm_policy 복제
-- ─────────────────────────────────────────────────────────────
CREATE TABLE core.tbl_event_rule (
    LIKE core.tbl_alarm_policy INCLUDING DEFAULTS INCLUDING COMMENTS
);

-- 개명
ALTER TABLE core.tbl_event_rule RENAME COLUMN policy_id   TO rule_id;
ALTER TABLE core.tbl_event_rule RENAME COLUMN policy_name TO rule_name;

-- 복제된 DEFAULT 는 원본 시퀀스(nextval)를 그대로 가리킨다 → 원본과의 숨은 결합을 끊고 전용 시퀀스를 준다.
ALTER TABLE core.tbl_event_rule ALTER COLUMN rule_id DROP DEFAULT;
CREATE SEQUENCE IF NOT EXISTS core.seq_event_rule_id AS bigint START 1;
ALTER TABLE core.tbl_event_rule ALTER COLUMN rule_id SET DEFAULT nextval('core.seq_event_rule_id');
ALTER SEQUENCE core.seq_event_rule_id OWNED BY core.tbl_event_rule.rule_id;

ALTER TABLE core.tbl_event_rule ADD CONSTRAINT pk_event_rule PRIMARY KEY (rule_id);

-- Active 축 지원 설정 (cooldown_sec 은 복제돼 남지만 평가에서 쓰지 않는다 — 화면 계약 유지용)
ALTER TABLE core.tbl_event_rule ADD COLUMN deadband      double precision;
ALTER TABLE core.tbl_event_rule ADD COLUMN suppress_mode varchar(16) NOT NULL DEFAULT 'WHILE_ACTIVE';
COMMENT ON COLUMN core.tbl_event_rule.deadband      IS '해소 판정 여유값 — 임계 근처 요동(플래핑) 방지';
COMMENT ON COLUMN core.tbl_event_rule.suppress_mode IS 'WHILE_ACTIVE | UNTIL_ACKED';
COMMENT ON COLUMN core.tbl_event_rule.cooldown_sec  IS '(미사용) Active 축이 중복을 구조적으로 막아 불필요';

-- 데이터 복사 (rule_id 원본 값 유지 — 이력/화면의 정책 id 가 그대로 이어진다)
INSERT INTO core.tbl_event_rule
    (rule_id, rule_name, description, scope, category_id, device_id,
     tag_name, point_type, condition_kind, operator, trigger_value,
     sustain_sec, cooldown_sec, active, created_at, updated_at)
SELECT
     policy_id, policy_name, description, scope, category_id, device_id,
     tag_name, point_type, condition_kind, operator, trigger_value,
     sustain_sec, cooldown_sec, active, created_at, updated_at
FROM core.tbl_alarm_policy;

-- 복사한 id 다음부터 채번
SELECT setval('core.seq_event_rule_id',
              COALESCE((SELECT MAX(rule_id) FROM core.tbl_event_rule), 0) + 1,
              false);

-- ─────────────────────────────────────────────────────────────
-- 2) core.tbl_event_rule_level  ← core.tbl_alarm_policy_level 복제
-- ─────────────────────────────────────────────────────────────
CREATE TABLE core.tbl_event_rule_level (
    LIKE core.tbl_alarm_policy_level INCLUDING DEFAULTS INCLUDING COMMENTS
);

ALTER TABLE core.tbl_event_rule_level RENAME COLUMN policy_id TO rule_id;

ALTER TABLE core.tbl_event_rule_level ALTER COLUMN level_id DROP DEFAULT;
CREATE SEQUENCE IF NOT EXISTS core.seq_event_rule_level_id AS bigint START 1;
ALTER TABLE core.tbl_event_rule_level ALTER COLUMN level_id SET DEFAULT nextval('core.seq_event_rule_level_id');
ALTER SEQUENCE core.seq_event_rule_level_id OWNED BY core.tbl_event_rule_level.level_id;

ALTER TABLE core.tbl_event_rule_level ADD CONSTRAINT pk_event_rule_level PRIMARY KEY (level_id);

-- FK 는 여기서 명시 생성한다. ddl-auto 는 FK 를 소급 생성/변경하지 못하고,
-- 앱의 orphanRemoval 과 의미를 맞추려면 ON DELETE CASCADE 여야 한다(규칙 삭제 = 레벨 동반 삭제).
ALTER TABLE core.tbl_event_rule_level
    ADD CONSTRAINT fk_event_rule_level_rule
    FOREIGN KEY (rule_id) REFERENCES core.tbl_event_rule(rule_id) ON DELETE CASCADE;

CREATE INDEX IF NOT EXISTS idx_event_rule_level_rule ON core.tbl_event_rule_level (rule_id);

INSERT INTO core.tbl_event_rule_level
    (level_id, rule_id, level, threshold_value, icon, effect, display_order,
     outputs, created_at, updated_at)
SELECT
     level_id, policy_id, level, threshold_value, icon, effect, display_order,
     outputs, created_at, updated_at
FROM core.tbl_alarm_policy_level
-- 고아 레벨(정책이 지워졌는데 남은 행)은 FK 에 걸리므로 제외한다.
WHERE policy_id IN (SELECT rule_id FROM core.tbl_event_rule);

SELECT setval('core.seq_event_rule_level_id',
              COALESCE((SELECT MAX(level_id) FROM core.tbl_event_rule_level), 0) + 1,
              false);

-- ─────────────────────────────────────────────────────────────
-- 3) core.tbl_event  ← core.tbl_alarm_history 복제 + uuid PK + Active/Ack 축
-- ─────────────────────────────────────────────────────────────
CREATE TABLE core.tbl_event (
    LIKE core.tbl_alarm_history INCLUDING DEFAULTS INCLUDING COMMENTS
);

-- 개명. 기존 bigserial PK 는 legacy_alarm_id 로 남겨 과거 이력과 대조할 수 있게 한다.
ALTER TABLE core.tbl_event RENAME COLUMN alarm_id    TO legacy_alarm_id;
ALTER TABLE core.tbl_event RENAME COLUMN policy_id   TO rule_id;
ALTER TABLE core.tbl_event RENAME COLUMN policy_name TO rule_name;

-- legacy_alarm_id 는 이제 참조용 값일 뿐이다: 원본 시퀀스 결합 해제 + NOT NULL 해제
-- (신규 INSERT 는 이 컬럼을 채우지 않는다).
ALTER TABLE core.tbl_event ALTER COLUMN legacy_alarm_id DROP DEFAULT;
ALTER TABLE core.tbl_event ALTER COLUMN legacy_alarm_id DROP NOT NULL;
COMMENT ON COLUMN core.tbl_event.legacy_alarm_id IS '이관 전 tbl_alarm_history.alarm_id (대조용, 신규 발생은 NULL)';

-- 사문화된 레거시 컬럼 제거 — outputs(jsonb) + tbl_event_action 이 역할을 모두 대체했다.
-- 복제본에서만 지우므로 원본 tbl_alarm_history 는 그대로다.
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS display_type;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS sop_template_id;
ALTER TABLE core.tbl_event DROP COLUMN IF EXISTS effect_enabled;

-- 새 PK: UUIDv7. 발생 시점에 event-server 가 만들어 채우므로 DB 기본값을 두지 않는다
-- (기존 행 백필에만 gen_random_uuid 를 쓴다 — 시간순 정렬은 보장되지 않음).
ALTER TABLE core.tbl_event ADD COLUMN event_id uuid;

-- Active 축(시스템 판단)
ALTER TABLE core.tbl_event ADD COLUMN active        boolean NOT NULL DEFAULT false;
ALTER TABLE core.tbl_event ADD COLUMN cleared_at    timestamptz;
ALTER TABLE core.tbl_event ADD COLUMN cleared_value varchar(255);
-- Ack 축(사람 판단)
ALTER TABLE core.tbl_event ADD COLUMN acked_at      timestamptz;
ALTER TABLE core.tbl_event ADD COLUMN acked_by      bigint;

COMMENT ON COLUMN core.tbl_event.active   IS '조건이 지금도 성립 중인가(시스템 판단)';
COMMENT ON COLUMN core.tbl_event.acked_at IS '운전원 확인 시각(사람 판단) — active 와 독립 축';

-- 데이터 복사 — 보관 정책과 맞춰 최근 2개월만 가져온다(원본에 전량 남아 있다).
-- 전량 이관하려면 아래 WHERE 절을 지운다.
INSERT INTO core.tbl_event
    (event_id, legacy_alarm_id, rule_id, rule_name, level, scope,
     device_id, device_key, point_id, tag_name, point_type, condition_kind,
     value_raw, threshold_value, operator, trigger_value, outputs, icon, effect,
     occurred_at, active, created_at, updated_at)
SELECT
     gen_random_uuid(), alarm_id, policy_id, policy_name, level, scope,
     device_id, device_key, point_id, tag_name, point_type, condition_kind,
     value_raw, threshold_value, operator, trigger_value, outputs, icon, effect,
     occurred_at, false, created_at, updated_at
FROM core.tbl_alarm_history
WHERE occurred_at >= now() - interval '2 months';

ALTER TABLE core.tbl_event ALTER COLUMN event_id SET NOT NULL;
ALTER TABLE core.tbl_event ADD CONSTRAINT pk_event PRIMARY KEY (event_id);

-- ★ 중복 발생 차단: 같은 규칙+포인트의 활성 이벤트는 1건만.
--   인메모리 맵이 틀려도(다중 인스턴스 등) DB 가 마지막으로 막는다.
--   ※ point_id 가 NULL 인 행은 PostgreSQL 이 NULL 을 서로 다른 값으로 취급해 이 인덱스가 걸리지 않는다.
CREATE UNIQUE INDEX IF NOT EXISTS uk_event_active
    ON core.tbl_event (rule_id, device_id, point_id) WHERE active;

CREATE INDEX IF NOT EXISTS idx_event_occurred ON core.tbl_event (occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_event_active   ON core.tbl_event (active) WHERE active;
CREATE INDEX IF NOT EXISTS idx_event_device   ON core.tbl_event (device_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_event_level    ON core.tbl_event (level);

-- ─────────────────────────────────────────────────────────────
-- 4) 액션 로그 (신규) — 1 event : N action
--    채널별 발행/완료를 독립 추적한다. event 에 채널별 컬럼을 붙이지 않는 이유:
--    채널 6종 × (상태/시각/처리자) = 컬럼 18개가 되고 채널 추가 시마다 스키마가 바뀐다.
-- ─────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS core.tbl_event_action (
    action_id     uuid NOT NULL,
    event_id      uuid        NOT NULL,          -- 소프트 참조(FK 없음: 보관 정책 자유도 확보)
    channel       varchar(20) NOT NULL,          -- POPUP|SOP|CCTV|SMS|EMAIL|DEVICE_CONTROL
    status        varchar(20) NOT NULL,          -- PENDING|SENT|IN_PROGRESS|DONE|FAILED|SKIPPED
    payload       jsonb,                         -- 발행 내용(sop templateId, sms 수신자, 제어 대상 …)
    result        jsonb,                         -- 완료 결과(SOP 단계별 응답 등)
    issued_at     timestamptz NOT NULL DEFAULT now(),
    completed_at  timestamptz,
    completed_by  bigint,
    error_message text,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_event_action PRIMARY KEY (action_id)
);
CREATE INDEX IF NOT EXISTS idx_event_action_event   ON core.tbl_event_action (event_id);
CREATE INDEX IF NOT EXISTS idx_event_action_channel ON core.tbl_event_action (channel, status);
CREATE INDEX IF NOT EXISTS idx_event_action_issued  ON core.tbl_event_action (issued_at DESC);
-- 한 이벤트에 같은 채널은 1건(재발행은 status 갱신으로)
CREATE UNIQUE INDEX IF NOT EXISTS uk_event_action_channel
    ON core.tbl_event_action (event_id, channel);

COMMIT;

-- ─────────────────────────────────────────────────────────────
-- 5) 보관 정책 — 2개월
--    스케줄러(pg_cron 또는 외부 배치)에서 주기 호출한다.
--    Active 축 중복 억제로 이벤트 건수가 적어 파티셔닝 대신 삭제로 충분하다.
--    ※ 활성(active) 이벤트는 오래돼도 지우지 않는다(아직 해소되지 않은 문제).
--    ※ 신규 테이블만 대상이다. 원본 tbl_alarm_history 는 건드리지 않는다.
-- ─────────────────────────────────────────────────────────────
CREATE OR REPLACE FUNCTION core.purge_events(retain_months int DEFAULT 2)
RETURNS TABLE(deleted_actions bigint, deleted_events bigint)
LANGUAGE plpgsql AS $$
DECLARE
    cutoff timestamptz := now() - (retain_months || ' months')::interval;
    a_cnt bigint;
    e_cnt bigint;
BEGIN
    DELETE FROM core.tbl_event_action ea
     USING core.tbl_event e
     WHERE ea.event_id = e.event_id
       AND e.occurred_at < cutoff
       AND e.active = false;
    GET DIAGNOSTICS a_cnt = ROW_COUNT;

    DELETE FROM core.tbl_event
     WHERE occurred_at < cutoff
       AND active = false;
    GET DIAGNOSTICS e_cnt = ROW_COUNT;

    RETURN QUERY SELECT a_cnt, e_cnt;
END $$;

-- 수동 실행 예: SELECT * FROM core.purge_events(2);
-- pg_cron 사용 시:
--   SELECT cron.schedule('purge-events', '0 4 * * *', $$SELECT core.purge_events(2)$$);


-- ═════════════════════════════════════════════════════════════
-- 검증 (실행 후 확인)
-- ═════════════════════════════════════════════════════════════
-- 복사 건수 대조
--   SELECT (SELECT count(*) FROM core.tbl_alarm_policy)       AS src_rule,
--          (SELECT count(*) FROM core.tbl_event_rule)         AS dst_rule,
--          (SELECT count(*) FROM core.tbl_alarm_policy_level) AS src_level,
--          (SELECT count(*) FROM core.tbl_event_rule_level)   AS dst_level,
--          (SELECT count(*) FROM core.tbl_alarm_history
--            WHERE occurred_at >= now() - interval '2 months') AS src_event_2m,
--          (SELECT count(*) FROM core.tbl_event)              AS dst_event;
--
-- FK 에 걸려 제외된 고아 레벨 확인(있으면 원본에만 남는다)
--   SELECT count(*) FROM core.tbl_alarm_policy_level l
--    WHERE NOT EXISTS (SELECT 1 FROM core.tbl_alarm_policy p WHERE p.policy_id = l.policy_id);
--
-- 채번 정상 여부
--   SELECT last_value FROM core.seq_event_rule_id;
--   SELECT last_value FROM core.seq_event_rule_level_id;

-- ═════════════════════════════════════════════════════════════
-- 롤백 (신규 테이블만 제거 — 원본은 애초에 변경하지 않았으므로 그대로다)
-- ═════════════════════════════════════════════════════════════
--   BEGIN;
--   DROP TABLE IF EXISTS core.tbl_event_action;
--   DROP TABLE IF EXISTS core.tbl_event;
--   DROP TABLE IF EXISTS core.tbl_event_rule_level;
--   DROP TABLE IF EXISTS core.tbl_event_rule;
--   DROP SEQUENCE IF EXISTS core.seq_event_rule_level_id;
--   DROP SEQUENCE IF EXISTS core.seq_event_rule_id;
--   DROP FUNCTION IF EXISTS core.purge_events(int);
--   ALTER TABLE core.tbl_event_rule_legacy_20260904 RENAME TO tbl_event_rule;  -- 0) 되돌리기
--   COMMIT;
