-- tbl_device_point: point_name → description 리네임 + point_display_name 추가
-- 배경: 포인트 설명 컬럼명을 description 으로 정리하고, 별도 표시명(point_display_name)을 추가한다.
-- 주의: ddl-auto=update 는 RENAME 을 하지 못한다. 코드 배포 전에 이 스크립트를 먼저 1회 실행해야
--       기존 point_name 데이터가 description 으로 보존된다. (미실행 시 빈 description 신규생성 + point_name 고아)
-- 대상 DB: core.tbl_device_point

ALTER TABLE core.tbl_device_point RENAME COLUMN point_name TO description;
ALTER TABLE core.tbl_device_point ADD COLUMN IF NOT EXISTS point_display_name varchar(255);

-- 참고: XN/SI 외부 뷰의 point_name 은 별개 컬럼이며 이 스크립트와 무관하다(변경하지 않음).
