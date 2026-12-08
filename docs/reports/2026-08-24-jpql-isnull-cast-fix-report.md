# 작업 보고서 — JPQL 선택필터 `IS NULL` 타입추론 오류(CAST) 수정

- 작성일: 2026-08-24
- 승인: 사용자 직접 승인("CAST 문법으로 적용해줘")
- 모듈: hana-digitaltwin(realtime · alarm 리포지토리)

## 배경 (버그)
PostgreSQL 에러 `$2 매개 변수의 자료형을 알수가 없습니다`.
- 원인: JPQL "선택필터" 관용구 `(:from IS NULL OR col >= :from)` 에서 `:from IS NULL` 자리는
  비교대상(컬럼) 문맥이 없어 타입 힌트가 0. 여기에 `from=null` 바인딩이 겹치면 드라이버가
  타입 없이(unspecified) 보내 Parse 단계에서 파라미터 타입 확정 불가 → 실패.
- text 계열은 `unknown→text` 기본해석으로 대개 구제되나, timestamptz/bigint 등은 구제 안 됨.

## 변경
`IS NULL` 위치의 파라미터를 CAST로 타입 고정(비교 브랜치는 무변경 → 검색 의미 동일).
- `realtime/repository/DeviceValueHistoryRepository#findByDeviceAndPeriod`
  - `(:from IS NULL ...)` → `(CAST(:from AS timestamp) IS NULL ...)`, `:to` 동일.
- `alarm/repository/AlarmHistoryRepository#findByOptionalFilters`
  - `:from`/`:to` → `CAST(... AS timestamp)`, `:deviceId` → `CAST(... AS long)`, `:level` → `CAST(... AS string)`.
  - (deviceId=Long 은 timestamp 와 동일 실패클래스라 함께 방어. level=String 은 일관성 차원 방어.)

## 검증
- `:hana-digitaltwin:compileJava` PASS (EXIT 0).
- HQL cast 타깃(`timestamp`/`long`/`string`)은 Hibernate6 표준. 실제 SQL 산출·타입해소는 실기동/호출 시 확정.

## 남은 확인(스모크)
1. `from`/`to` = null 로 이력 조회 시 에러 없이 전체 반환.
2. `from`/`to` 값 지정 시 기간 필터 정상.
3. AlarmHistory `deviceId=null`, `level=null` 조합 조회 정상.
