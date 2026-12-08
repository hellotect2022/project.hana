# 작업 보고서 — tbl_device_point point_name→description 리네임 + point_display_name 추가

- 작성일: 2026-08-24
- 승인: `qa/change-requests/2026-08-24-device-point-rename-description-add-displayname.md`
- 결정: JSON 키도 description 전면 변경 / point_display_name 응답·등록·엑셀까지

## 백엔드 변경 (hana-digitaltwin) — 컴파일 PASS(EXIT 0)
### 엔티티
- `device/entity/DevicePoint`: `pointName`(`point_name`) → `description`(`@Column description`). `pointDisplayName`(`@Column point_display_name`, nullable) 추가.

### 리포지토리 `device/repository/DevicePointRepository`
- JPQL 검색 `p.pointName` → `p.description` (6곳).
- 네이티브 SQL 컬럼 `point_name` → `description`: bulkRename UPDATE, bulkUpdateSchemaFields UPDATE, bulkInsert INSERT 컬럼목록. 바인딩 `:pointName` 파라미터명은 내부용이라 유지.

### DTO
- `DevicePointResponse` / `DevicePointMappingItemResponse` / `DevicePointRegisterItem`: `pointName`→`description`, `pointDisplayName` 추가. from()/빌더 getter 반영.

### 서비스
- `DeviceService`(등록): `item.description()` 사용, 빌더 `.description(..)` + `.pointDisplayName(item.pointDisplayName())`.
- `DevicePointMappingExcelService`: export `getDescription()`/`getPointDisplayName()`. 헤더 `포인트명`→`설명`, `표시명` 열 추가(HEADERS + 셀 인덱스 0..10 재배치). import 는 point_key/ref_* 를 헤더명으로 탐색 → 열 추가/리네임 무영향.
- `DevicePointSchemaSyncService`: `resolvePointName` 값이 이제 description 컬럼(네이티브)에 저장됨 — 코드 변경 없이 승계.

### DDL (수동, 배포 전 선실행)
- `scripts/point-mapping/2026-08-24-device-point-rename-description.sql`
  - `RENAME COLUMN point_name TO description;` + `ADD COLUMN IF NOT EXISTS point_display_name varchar(255);`
  - ddl-auto 는 rename 불가 → 코드 먼저 뜨면 데이터 고아. 선실행 필수.

## 무영향 확인
- XN/SI 외부 뷰 `point_name`(게이트웨이 `DbViewReadService`, `XnPointData`) 무변경.
- 잔여 `getPointName`/`.pointName(` 참조 0건(주석·상수명만 존재).

## 프론트 (05-06) — react-frontend-agent 완료
변경(A, tbl_device_point 유래 `pointName`→`description` + `pointDisplayName`):
- `services/deviceService.ts`: DevicePointRegisterItem / DeviceLogicalPointDTO(GET /device/{id}/points) / DevicePointMappingItemDTO(GET /device/points/mapping) 타입 3종.
- `DeviceDetailModal.tsx`(486 `p.description`), `DevicePointMappingPage.tsx`(377 `row.description`), `DeviceRegistForm.tsx`(등록 payload `description`+`pointDisplayName:null`).

무변경(B, XN 유래) — 계획서 정정:
- **`DevicePointMappingModal.tsx`(40·73)**: 계획서는 A로 봤으나 실제 데이터가 `POST /device/xn/points`(XN 후보) 유래. 해당 엔드포인트는 백엔드에 존재하지 않고 tbl_device_point 응답이 아님 → **미변경이 정답**(에이전트가 소스 추적으로 정정).
- `CommandPointModal.tsx`, `DeviceValueHistoryPage.tsx`, `deviceService.ts` XnPointData 타입.

주의: 프론트 `fetchDevicePointsAPI`(POST /device/xn/points)는 현재 백엔드에 매핑이 없음(프론트 선행/미구현) — 이번 rename과 무관하나 별도 확인 대상.

## 검증
- `:hana-digitaltwin:compileJava` PASS(EXIT 0). 실기동 스모크: 포인트 조회/등록/매핑조회 응답 description·pointDisplayName 노출, 엑셀 열 확인, description 검색, import 회귀無.
