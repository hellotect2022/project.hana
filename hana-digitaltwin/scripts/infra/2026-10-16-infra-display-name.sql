-- 2026-10-16 인프라 표시 이름 추가 (관리자 인프라 등록/수정 화면 "표시 이름")
-- ddl-auto=update 로도 컬럼은 생기지만, tbl_device_infra 는 수동 스크립트가 정본이라 함께 둔다. 여러 번 실행해도 안전.

ALTER TABLE core.tbl_device_infra ADD COLUMN IF NOT EXISTS infra_display_name varchar(200);

COMMENT ON COLUMN core.tbl_device_infra.infra_display_name IS '표시 이름(화면용). 없으면 infra_name 을 쓴다';
