-- 종합 현황: 에너지 자립률 영역 추가 (2026-10-23, 카드 참조 방식)
--   자립률(%) = Σ(분자 카드 값 × 계수) ÷ Σ(분모 카드 값 × 계수) × 100
--   카드 = 금일 에너지 사용·생산 항목(tbl_overview_item). 구성 대상 member_type 'ITEM' 이 ref_item_id 로 가리킨다.
--
--   1) section 에 ENERGY_INDEPENDENCE 허용, 자립률은 값 출처·기간 없음(카드가 갖고 있음)
--   2) 구성 대상: member_type 'ITEM'(ref_item_id) 추가, role(분자/분모) · coefficient(계수=곱) · coefficient_expr(계수식) 추가
--      다른 영역은 role NULL, coefficient 1, coefficient_expr NULL
--   3) ref_item_id → tbl_overview_item FK (ON DELETE RESTRICT: 자립률이 쓰는 카드는 지울 수 없다)
--
-- ddl-auto=update 는 CHECK/FK 를 바꾸지 않으므로 서버 배포 전 1회 수동 실행. 여러 번 실행해도 안전(멱등).

BEGIN;

-- 1) 영역 허용값 · 값 출처 규칙
ALTER TABLE core.tbl_overview_item DROP CONSTRAINT IF EXISTS ck_overview_item_section;
ALTER TABLE core.tbl_overview_item
    ADD CONSTRAINT ck_overview_item_section
    CHECK (section IN ('ENERGY_USAGE', 'ENERGY_PRODUCTION', 'INFRA_STATUS', 'ENERGY_INDEPENDENCE'));

ALTER TABLE core.tbl_overview_item DROP CONSTRAINT IF EXISTS ck_overview_item_source;
ALTER TABLE core.tbl_overview_item
    ADD CONSTRAINT ck_overview_item_source CHECK (
        (section IN ('INFRA_STATUS', 'ENERGY_INDEPENDENCE') AND value_source IS NULL AND period IS NULL)
     OR (section IN ('ENERGY_USAGE', 'ENERGY_PRODUCTION') AND value_source = 'CURRENT_VALUE'  AND period IS NULL)
     OR (section IN ('ENERGY_USAGE', 'ENERGY_PRODUCTION') AND value_source = 'SNAPSHOT_DELTA' AND period IN ('TODAY', 'MONTH', 'YEAR'))
    );

COMMENT ON COLUMN core.tbl_overview_item.section IS
    'ENERGY_USAGE(금일 에너지 사용) / ENERGY_PRODUCTION(금일 에너지 생산) / INFRA_STATUS(통신 상태) / ENERGY_INDEPENDENCE(에너지 자립률)';

-- 2) 구성 대상 컬럼
ALTER TABLE core.tbl_overview_item_member ADD COLUMN IF NOT EXISTS role             varchar(16);
ALTER TABLE core.tbl_overview_item_member ADD COLUMN IF NOT EXISTS coefficient      numeric(18,6) NOT NULL DEFAULT 1;
ALTER TABLE core.tbl_overview_item_member ADD COLUMN IF NOT EXISTS ref_item_id      bigint;
ALTER TABLE core.tbl_overview_item_member ADD COLUMN IF NOT EXISTS coefficient_expr varchar(200);

ALTER TABLE core.tbl_overview_item_member DROP CONSTRAINT IF EXISTS ck_overview_member_type;
ALTER TABLE core.tbl_overview_item_member
    ADD CONSTRAINT ck_overview_member_type CHECK (
        (member_type = 'POINT'    AND point_id IS NOT NULL    AND category_id IS NULL AND tag_name IS NULL AND infra_id IS NULL AND ref_item_id IS NULL)
     OR (member_type = 'CATEGORY' AND category_id IS NOT NULL AND tag_name IS NOT NULL AND point_id IS NULL AND infra_id IS NULL AND ref_item_id IS NULL)
     OR (member_type = 'INFRA'    AND infra_id IS NOT NULL    AND point_id IS NULL AND category_id IS NULL AND tag_name IS NULL AND ref_item_id IS NULL)
     OR (member_type = 'ITEM'     AND ref_item_id IS NOT NULL AND point_id IS NULL AND category_id IS NULL AND tag_name IS NULL AND infra_id IS NULL)
    );

ALTER TABLE core.tbl_overview_item_member DROP CONSTRAINT IF EXISTS ck_overview_member_role;
ALTER TABLE core.tbl_overview_item_member
    ADD CONSTRAINT ck_overview_member_role CHECK (role IS NULL OR role IN ('NUMERATOR', 'DENOMINATOR'));

ALTER TABLE core.tbl_overview_item_member DROP CONSTRAINT IF EXISTS ck_overview_member_coefficient;
ALTER TABLE core.tbl_overview_item_member
    ADD CONSTRAINT ck_overview_member_coefficient CHECK (coefficient > 0);

-- 3) 참조 카드 FK + 인덱스
ALTER TABLE core.tbl_overview_item_member DROP CONSTRAINT IF EXISTS fk_overview_member_ref_item;
ALTER TABLE core.tbl_overview_item_member
    ADD CONSTRAINT fk_overview_member_ref_item
    FOREIGN KEY (ref_item_id) REFERENCES core.tbl_overview_item (item_id) ON DELETE RESTRICT;
CREATE INDEX IF NOT EXISTS idx_overview_member_ref_item ON core.tbl_overview_item_member (ref_item_id);

COMMENT ON COLUMN core.tbl_overview_item_member.member_type IS
    'POINT(포인트 1개) / CATEGORY(소분류 장비 전체의 태그 합산) / INFRA(인프라 통신 상태) / ITEM(다른 카드 참조 — 자립률)';
COMMENT ON COLUMN core.tbl_overview_item_member.role IS
    'ENERGY_INDEPENDENCE 전용 — NUMERATOR(분자, 생산) / DENOMINATOR(분모, 소비). 다른 영역은 NULL';
COMMENT ON COLUMN core.tbl_overview_item_member.coefficient IS
    'ENERGY_INDEPENDENCE 전용 — 참조 카드 값에 곱할 계수(= coefficient_expr 의 곱). 다른 영역은 1';
COMMENT ON COLUMN core.tbl_overview_item_member.ref_item_id IS
    'ITEM — 참조 카드 tbl_overview_item.item_id(금일 에너지 사용·생산)';
COMMENT ON COLUMN core.tbl_overview_item_member.coefficient_expr IS
    'ENERGY_INDEPENDENCE 전용 — 계수식(곱할 숫자를 * 로 연결, 예: 10.5*1.1). 원래 수식을 그대로 남긴다';

COMMIT;
