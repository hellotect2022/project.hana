-- 인프라 마스터(tbl_device_infra) + 장비 소속 FK + current_value 상태 컬럼 (설계 v2.2)
-- ddl-auto=update 는 UNIQUE/DEFAULT/FK 를 소급 생성하지 않으므로 배포 전 1회 수동 실행 필수.
-- 실행 순서: 이 SQL → hana-digitaltwin(신규 엔티티) 기동 → (게이트 해소 후) event/gateway 2차.

BEGIN;

-- 1) 인프라 마스터
CREATE TABLE IF NOT EXISTS core.tbl_device_infra (
    infra_id       bigserial PRIMARY KEY,                  -- 우리 아이디 체계(PK)
    ref_infra_code varchar(100) UNIQUE,                    -- 외부 매핑 키 = vw_02 식별 컬럼 값(soft ref). 수동 타입(NVR 등)은 NULL 허용
    infra_name     varchar(200) NOT NULL,
    infra_type     varchar(32)  NOT NULL,                  -- REPEATER | NVR | VMS | MIDDLEWARE | ETC
    network_state  varchar(32)  NOT NULL DEFAULT 'UNKNOWN',-- ConnectionState(CONNECTED/DISCONNECTED/UNKNOWN)
    last_comm_at   timestamptz,                            -- 매 스냅샷 갱신(전이 시각 아님)
    active         boolean      NOT NULL DEFAULT true,     -- 관리자 활성/비활성
    properties     jsonb,                                  -- 타입별 속성(뷰 원본 보존 포함)
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now()
);
COMMENT ON TABLE core.tbl_device_infra IS '인프라 마스터(중계기/NVR/VMS/미들웨어) — 장비 통신상태 상속의 소스';

-- 2) 전이 이력(장애 추적)
CREATE TABLE IF NOT EXISTS core.tbl_device_infra_history (
    id         bigserial PRIMARY KEY,
    infra_id   bigint      NOT NULL,
    prev_state varchar(32),
    new_state  varchar(32) NOT NULL,
    changed_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_device_infra_history_infra ON core.tbl_device_infra_history (infra_id, changed_at DESC);

-- 3) 장비 소속(진짜 FK — 내부 마스터 간 관계)
ALTER TABLE core.tbl_device ADD COLUMN IF NOT EXISTS infra_id bigint;
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_device_infra') THEN
        ALTER TABLE core.tbl_device
            ADD CONSTRAINT fk_device_infra FOREIGN KEY (infra_id)
            REFERENCES core.tbl_device_infra (infra_id) ON DELETE SET NULL;
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_device_infra ON core.tbl_device (infra_id);

-- 4) 통신상태는 상태 테이블에(v2.1) — 상속값 저장 컬럼
ALTER TABLE core.tbl_device_current_value
    ADD COLUMN IF NOT EXISTS connection_state varchar(32) NOT NULL DEFAULT 'UNKNOWN';

-- 참고: tbl_device.connection_state 컬럼은 폐기 예정(판독 소스에서 제외) — 당장 drop 하지 않음.

COMMIT;
