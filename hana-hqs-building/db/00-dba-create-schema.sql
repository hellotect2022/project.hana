-- =====================================================================
-- [DBA 실행용] hana-hqs-building 전용 스키마 생성 — 최초 1회
-- 실행 순서: 00(스키마) → 01(테이블) → 02(timescale) → 03(시드)   ※ Flyway 미사용, 모두 수동 실행
--
-- 왜 필요한가: testuser 에는 hdt DB 의 CREATE 권한이 없다
--   (2026-12-02 확인: has_database_privilege('testuser','hdt','CREATE') = false)
--   → 슈퍼유저(또는 DB 소유자)가 스키마를 만들고 소유자를 mpole 로 둔다.
--   01~03 도 소유자(mpole) 계정으로 실행한다. 2026-12-02 개발 DB 에는 실행 완료(소유자 mpole).
--
-- 실행 계정: postgres(슈퍼유저) 또는 hdt DB 소유자
-- 대상: 192.168.250.88:5432 / hdt  (운영 배포 시 해당 서버·계정으로 바꿔 실행)
-- 영향: 신규 스키마 1개. 기존 core 스키마·테이블 변경 없음
-- 롤백: DROP SCHEMA IF EXISTS hqs_building CASCADE;
-- =====================================================================

CREATE SCHEMA IF NOT EXISTS hqs_building AUTHORIZATION mpole;

-- 확인
SELECT nspname, pg_get_userbyid(nspowner) AS owner
  FROM pg_namespace WHERE nspname = 'hqs_building';
