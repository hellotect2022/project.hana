# 작업 보고서 — 스키마 표시이름(tagDisplayName) → point_display_name 연결

- 작성일: 2026-08-24
- 승인: `qa/change-requests/2026-08-24-schema-tagdisplayname-to-point-display-name.md`
- 선행: point_display_name 컬럼/DTO/엑셀(2026-08-24-device-point-rename-description)

## 백엔드 (hana-digitaltwin) — 컴파일 PASS(EXIT 0)
- `device/schema/PointSchemaDefinition`: `String tagDisplayName` 필드 추가(tagDesc 뒤, isDisplay 앞).
- `device/repository/DevicePointRepository` — 스키마싱크 bulk 3종에 point_display_name 반영:
  - `bulkRenameByCategoryId` / `bulkUpdateSchemaFieldsByCategoryIdAndTagName`: UPDATE 에 `point_display_name = :pointDisplayName` + `@Param`.
  - `bulkInsertByCategoryIdAndTag`: INSERT 컬럼 + SELECT 값 `:pointDisplayName` + `@Param`.
- `device/service/DevicePointSchemaSyncService`:
  - 3개 bulk 호출에 `definition.tagDisplayName()` 인자 전달.
  - `normalizeSchema` 의 `new PointSchemaDefinition(...)` 생성자에 tagDisplayName 추가(컴파일 오류 수정).

## 프론트 (05-06) — react-frontend-agent 완료
- `CategoryManageForm.tsx`: 스키마 테이블에 "표시이름" 열(헤더 STh 7개·셀 STd 7개 정렬 일치), 기본값/로드/저장/JSON미리보기에 tagDisplayName 반영.
- `DeviceRegistForm.tsx`: `buildPointRowsFromSchema` 가 pointDisplayName 을 `s.tagDisplayName?.trim() || null` 로 매핑, JSDoc 갱신.
- `deviceService.ts`: `updateCategorySchemaAPI` 스키마 배열 typedef 에 tagDisplayName(및 누락됐던 tagDesc) 정합 보완.

## 동작
- 카테고리 스키마 저장 후 적용 경로(DevicePointSchemaSyncService)로 카테고리 내 포인트 point_display_name 채움/갱신(스키마 주도 = 덮어쓰기).
- 신규 장비 등록 시 register payload 의 pointDisplayName 로 전달.

## DB
- 마이그레이션 불필요: schema_definitions 는 JSONB(엔티티 필드), point_display_name 컬럼은 선행 작업에서 이미 추가.

## 검증
- `:hana-digitaltwin:compileJava` PASS. 스모크: 스키마 표시이름 저장→재로드 왕복, 카테고리 적용 시 point_display_name 채움, 장비등록 pointDisplayName 전송, 엑셀 표시명 열.
