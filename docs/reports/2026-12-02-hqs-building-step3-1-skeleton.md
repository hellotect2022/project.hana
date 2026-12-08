# 작업 보고서 — HQS 건물관리 서비스 3-1 골격

- 일자: 2026-12-02 · 작업: 메인 세션(오케스트레이터) · 승인: 사용자 "다음 단계 진행"(설계 승인)
- 설계: `docs/integration/hqs-building/02~04`

## 변경 내역

| 구분 | 파일 | 내용 |
|---|---|---|
| 생성 | `hana-hqs-building/` | skill `mpole-api-base`로 생성. Spring Boot 4.2.0 · Gradle 9.9.3 · Java 21 · Scalar · JdbcClient · Flyway |
| 수정 | `src/main/resources/application.yml` | datasource URL `?currentSchema=hqs_building` · Flyway `enabled: ${FLYWAY_ENABLED:false}` + `schemas/default-schema: hqs_building` · 포트 `${SERVER_PORT:8095}` |
| 수정 | `application-local.yml` | Scalar 주석의 포트를 8095로 |
| 수정 | `src/test/.../DataSourcePropertiesTest.java` | 기대 URL에 `?currentSchema=hqs_building`을 붙임 (의도한 변경) |
| 신규 | `db/migration/V1__init.sql` | 테이블 22개 (설계 02 §3과 같음 — 설계서 요약에서 21로 잘못 셈) + **전 테이블·전 컬럼 COMMENT**(원본 필드는 `[Partner: 필드명]`). pg_temp에서 트랜잭션으로 실행하고 롤백해 검증: 22 테이블, 코멘트 누락 0 |
| 신규 | `db/migration/V2__timescale.sql` | 확장이 있을 때만 하이퍼테이블 3개로 전환. 확장 스키마를 동적으로 찾음(실DB는 `core`에 설치됨) |
| 신규 | `db/migration/V3__seed.sql` | 화면 층 25개(ALL·PH 포함, 실측 floorId 매핑) · 코드 18개 |
| 신규 | `db/00-dba-create-schema.sql` | DBA용 스키마 생성 스크립트 |
| 위키 | llm-wiki `mpole-api-standard-base-template.md` | 에러 번호 대역 3000~3999 = hana-hqs-building 등록 |

루트 `settings.gradle`·`build.gradle`은 변경하지 않았다(독립 프로젝트).

## 추가 변경 (같은 날, 사용자 지시: Flyway 미사용)

| 구분 | 파일 | 내용 |
|---|---|---|
| 수정 | `build.gradle` | flyway 의존성 3줄 제거 (starter·database-postgresql·starter-flyway-test) |
| 수정 | `application.yml` | `spring.flyway` 블록 제거 |
| 이동 | `src/main/resources/db/migration/V1~V3` → `db/01-create-tables.sql`·`02-timescale.sql`·`03-seed.sql` | 수동 실행 스크립트로 전환, 01·03 앞에 `SET search_path TO hqs_building` 추가. `src/main/resources/db/` 삭제 |
| 수정 | `db/00-dba-create-schema.sql` | 실행 순서 00→03 안내. 사용자가 `AUTHORIZATION mpole`로 수정해 실행함(소유자 mpole) |
| 문서 | 02·03·04 설계서 | Flyway 언급을 수동 SQL로 교체 |

재검증: `gradlew test` 21/21 PASS. (위 표의 Flyway 관련 항목은 이 변경으로 대체됨)

## 검증

- `gradlew test` → **21/21 PASS** (DB 없이 실행)
- DB 조회 전용 점검(192.168.250.88/hdt, testuser):
  - `has_database_privilege(CREATE)` = **false** → Flyway가 스키마를 만들 수 없음 ⚠
  - TimescaleDB 2.24.0 설치됨(`core` 스키마), PostgreSQL 17.9
  - `hqs_building` 스키마 없음
- **DB 변경 없음**(Flyway 미실행)

## 남은 일 / 위험

1. **DBA가 `db/00-dba-create-schema.sql`을 실행해야 한다**(슈퍼유저). 그다음 `FLYWAY_ENABLED=true`로 1회 기동하면 V1~V3이 적용된다. 운영 서버도 같은 절차를 밟는다.
2. Scalar는 운영 기본값이 off다. Unity 담당자에게 공개하려면 배포 서버에 `SCALAR_ENABLED`를 켜거나 `scalar.enabled`를 설정해야 한다 → 3-3에서 정리
3. 다음: 3-2 동기화(Partner 클라이언트 + 잡). 라우터를 제거한 뒤에는 실측 샘플로 `MockRestServiceServer` 테스트를 진행한다.
