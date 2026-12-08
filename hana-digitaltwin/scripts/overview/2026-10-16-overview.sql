-- ============================================================================
-- 2026-10-16  종합 현황(overview) 설정 — 클라이언트 메인 "종합 현황" 패널에 보일 항목
--
--   tbl_overview_item         카드 한 칸(영역·표시 이름·값 출처·기간·단위/배율/자릿수·순서·사용 여부)
--   tbl_overview_item_member  그 칸을 구성하는 대상(포인트 / 분류(소분류+태그) / 인프라). 여러 개면 합산
--
--   값 출처(value_source)
--     CURRENT_VALUE   tbl_device_current_value 현재값 그대로(합)
--     SNAPSHOT_DELTA  현재값 − tbl_energy_snapshot 기간 시작 값(합, 음수는 0). 기간(period) = TODAY / MONTH / YEAR
--                     누적 옵션(스키마 accumulate=true) 대상만 저장 가능 — 앱이 저장 시 검사한다
--   INFRA_STATUS 영역은 계산하지 않으므로 value_source·period 가 NULL
--
--   포인트·분류·인프라는 FK 없이 id 만 둔다(소프트 참조, tbl_energy_snapshot 과 같은 방식).
--   대상이 지워지면 관리 화면에 "삭제됨"으로 보이고 계산에서 빠진다.
--
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- 실행  mpole 계정(core 스키마 소유자) — digitaltwin 기동 전. 여러 번 실행해도 안전(IF NOT EXISTS)
-- ============================================================================

CREATE TABLE IF NOT EXISTS core.tbl_overview_item (
    item_id       bigserial     PRIMARY KEY,
    section       varchar(32)   NOT NULL,
    label         varchar(100)  NOT NULL,
    value_source  varchar(32),
    period        varchar(16),
    unit          varchar(20),
    scale         numeric(18,6) NOT NULL DEFAULT 1,
    decimals      smallint      NOT NULL DEFAULT 1,
    sort_order    integer       NOT NULL DEFAULT 0,
    active        boolean       NOT NULL DEFAULT true,
    created_at    timestamptz   NOT NULL DEFAULT now(),
    updated_at    timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT ck_overview_item_section CHECK (section IN ('ENERGY_USAGE', 'ENERGY_PRODUCTION', 'INFRA_STATUS')),
    CONSTRAINT ck_overview_item_source  CHECK (
        (section = 'INFRA_STATUS' AND value_source IS NULL AND period IS NULL)
     OR (section <> 'INFRA_STATUS' AND value_source = 'CURRENT_VALUE'  AND period IS NULL)
     OR (section <> 'INFRA_STATUS' AND value_source = 'SNAPSHOT_DELTA' AND period IN ('TODAY', 'MONTH', 'YEAR'))
    ),
    CONSTRAINT ck_overview_item_scale   CHECK (scale > 0),
    CONSTRAINT ck_overview_item_decimals CHECK (decimals BETWEEN 0 AND 6)
);

CREATE INDEX IF NOT EXISTS idx_overview_item_section ON core.tbl_overview_item (section, sort_order);

COMMENT ON TABLE  core.tbl_overview_item              IS '종합 현황 패널 항목(카드 한 칸). 2026-10-16';
COMMENT ON COLUMN core.tbl_overview_item.section      IS 'ENERGY_USAGE(금일 에너지 사용) / ENERGY_PRODUCTION(금일 에너지 생산) / INFRA_STATUS(통신 상태)';
COMMENT ON COLUMN core.tbl_overview_item.label        IS '화면 표시 이름';
COMMENT ON COLUMN core.tbl_overview_item.value_source IS 'CURRENT_VALUE(현재값) / SNAPSHOT_DELTA(현재값 - 스냅샷 기간 시작 값). INFRA_STATUS 는 NULL';
COMMENT ON COLUMN core.tbl_overview_item.period       IS 'SNAPSHOT_DELTA 기간 시작: TODAY(오늘 00:00) / MONTH(1일 00:00) / YEAR(1월 1일 00:00), KST';
COMMENT ON COLUMN core.tbl_overview_item.unit         IS '표시 단위';
COMMENT ON COLUMN core.tbl_overview_item.scale        IS '표시 배율(값 x scale). 예 kWh -> MWh = 0.001';
COMMENT ON COLUMN core.tbl_overview_item.decimals     IS '소수 자릿수(0~6)';
COMMENT ON COLUMN core.tbl_overview_item.sort_order   IS '영역 안 표시 순서(작을수록 앞)';
COMMENT ON COLUMN core.tbl_overview_item.active       IS 'false 면 클라이언트에 표시하지 않음';

CREATE TABLE IF NOT EXISTS core.tbl_overview_item_member (
    member_id    bigserial    PRIMARY KEY,
    item_id      bigint       NOT NULL REFERENCES core.tbl_overview_item (item_id) ON DELETE CASCADE,
    member_type  varchar(16)  NOT NULL,
    point_id     bigint,
    category_id  bigint,
    tag_name     varchar(100),
    infra_id     bigint,
    sort_order   integer      NOT NULL DEFAULT 0,
    CONSTRAINT ck_overview_member_type CHECK (
        (member_type = 'POINT'    AND point_id IS NOT NULL    AND category_id IS NULL AND tag_name IS NULL AND infra_id IS NULL)
     OR (member_type = 'CATEGORY' AND category_id IS NOT NULL AND tag_name IS NOT NULL AND point_id IS NULL AND infra_id IS NULL)
     OR (member_type = 'INFRA'    AND infra_id IS NOT NULL    AND point_id IS NULL AND category_id IS NULL AND tag_name IS NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_overview_member_item ON core.tbl_overview_item_member (item_id, sort_order);

COMMENT ON TABLE  core.tbl_overview_item_member             IS '종합 현황 항목의 구성 대상(여러 개면 합산). 2026-10-16';
COMMENT ON COLUMN core.tbl_overview_item_member.member_type IS 'POINT(포인트 1개) / CATEGORY(소분류 장비 전체의 태그 합산) / INFRA(인프라 통신 상태)';
COMMENT ON COLUMN core.tbl_overview_item_member.point_id    IS 'POINT — tbl_device_point.point_id(소프트 참조)';
COMMENT ON COLUMN core.tbl_overview_item_member.category_id IS 'CATEGORY — 소분류 tbl_device_category.category_id(소프트 참조)';
COMMENT ON COLUMN core.tbl_overview_item_member.tag_name    IS 'CATEGORY — 합산할 포인트 태그명';
COMMENT ON COLUMN core.tbl_overview_item_member.infra_id    IS 'INFRA — tbl_device_infra.infra_id(소프트 참조)';

-- 확인
-- SELECT table_name FROM information_schema.tables WHERE table_schema = 'core' AND table_name LIKE 'tbl_overview%';
-- → 2행

-- 롤백
-- DROP TABLE IF EXISTS core.tbl_overview_item_member;
-- DROP TABLE IF EXISTS core.tbl_overview_item;
