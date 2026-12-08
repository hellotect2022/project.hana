# 작업 보고서 — 원천 소스(`data_source`)를 카테고리 스키마 필드로 승격

- **일자**: 2026-09-07
- **담당**: spring-backend-agent (hana-digitaltwin) + 프론트(`05-06.hanadream_web_new`, 사용자 지시로 동일 Loop 수행)
- **승인**: 사용자 승인 완료 ("어 전부 진행해줘")
- **상태**: 코드 적용 완료 / 백엔드 컴파일 PASS · 프론트 빌드 PASS / **실기동 스모크 미실시**
- **선행**: [플래그 도입](2026-09-07-point-data-source-flag-report.md) · [관리자 API](2026-09-07-point-data-source-admin-api-report.md)

---

## 1. 문제

`DevicePointSchemaSyncService` 가 카테고리 스키마로 포인트를 자동 생성할 때 `data_source` 를
지정하지 않아 **전부 null(=VIEW01)** 이 됐다. AMQP/DERIVED 장비를 새로 추가할 때마다
관리자가 매핑 화면에서 포인트를 하나하나 다시 찍어야 하고, **까먹으면 조용히 값이 덮인다**(에러 없음).

---

## 2. 판단 근거 — 기존 정책이 답을 정해줬다

`DevicePointSchemaSyncService` 는 이미 필드를 두 종류로 나눠 취급하고 있었다.

| 성격 | 예 | 스키마 저장 시 |
|---|---|---|
| **태그가 무엇인가** (장비 종류 공통) | `point_type`, `unit`, `description`, `point_display_name`, `active` | **덮어씀** (`bulkUpdateSchemaFieldsByCategoryIdAndTagName`) |
| **이 장비의 이 포인트가 외부 어디에 붙나** (인스턴스별) | `ref_device_code`, `ref_point_code` | 건드리지 않음 |

`data_source` 는 "이 태그의 값이 **어느 파이프라인으로** 들어오는가"다.
부스 카테고리의 `occ` 는 **모든 부스에서 AMQP** 이고 인스턴스마다 다를 이유가 없다
(다르다면 그건 다른 장비 종류라 카테고리를 나눠야 한다).

→ 명백히 **스키마 필드**다. 사용자 제안대로 스키마에 둔다.

### 얻는 것

1. 카테고리 한 번 설정 → 그 카테고리 전 포인트 자동 적용
2. 새 장비 등록 시 소스가 자동으로 따라감
3. **실수를 구조적으로 차단** — "까먹으면 데이터 손실"이던 구조를 없앤다

---

## 3. 핵심 규칙 — 빈 값은 "변경 없음"

스키마의 `dataSource` 가 비어 있으면 **기존 포인트 값을 유지한다.**

```sql
data_source = COALESCE(CAST(:dataSource AS varchar), p.data_source)
```

이 필드를 채우지 않은 기존 스키마를 저장했다고 해서 매핑 화면에서 개별 지정한 `AMQP`/`DERIVED` 가
지워지면, 그 포인트가 `VIEW01` 로 간주되어 gateway 기동 시 값이 null 로 덮인다.
되돌리려면 `"VIEW01"` 을 명시한다.

**매핑 API(`PUT /device/points/ref-mapping`)의 규칙과 동일**하다 — 일관성을 맞췄다.

`CAST(... AS varchar)` 는 null 바인딩 시 PostgreSQL 파라미터 타입추론 실패를 막기 위한 것이다
(2026-08-24 JPQL IS NULL 캐스트 수정 보고서와 같은 실패 클래스).

---

## 4. 변경 내용

### 백엔드

| 파일 | 내용 |
|---|---|
| `device/schema/PointSchemaDefinition.java` | `dataSource` 컴포넌트 추가. JSONB 라 **기존 데이터는 null 로 읽힘 → 마이그레이션 없음** |
| `device/repository/DevicePointRepository.java` | `bulkRenameByCategoryId` · `bulkUpdateSchemaFieldsByCategoryIdAndTagName` 에 `COALESCE` UPDATE, `bulkInsertByCategoryIdAndTag` 에 컬럼·값 추가 |
| `device/service/DevicePointSchemaSyncService.java` | 4개 호출부(rename·update·insert·백필)에 인자 전달 + `resolveDataSource()` 검증(미정의 코드는 예외) |

### 프론트

| 파일 | 내용 |
|---|---|
| `src/components/modal/device/CategoryManageForm.tsx` | 스키마 편집 표에 "원천 소스" 셀렉트. 선택지는 `/device/points/data-sources`(30분 캐시). 헤더·셀에 "저장 시 이 카테고리의 모든 장비 포인트에 적용" 안내 |
| `src/pages/device/DevicePointMappingPage.tsx` | 안내문에 "카테고리 스키마에 소스를 지정하면 저장 시 덮어쓰기됨" 추가 (select 는 유지) |

---

## 5. 매핑 화면 select 를 남긴 이유

`DevicePointRegisterItem` 경로로 **스키마 없이 만들어진 포인트**가 존재할 수 있다.
그 포인트는 카테고리 스키마가 없어 지정할 방법이 사라지므로 개별 지정 수단을 남겼다.
대신 스키마가 있는 포인트는 카테고리에서 지정하도록 안내문을 붙였다.

---

## 6. ⚠ 커진 위험 — 덮어쓰기 범위

스키마 필드가 되면서 **실수의 범위도 카테고리 전체**가 됐다.

- 이전: 매핑 화면에서 실수 → 포인트 1개
- 이후: 스키마에서 실수로 `AMQP` → `VIEW01` 저장 → **그 카테고리 전 장비의 값이 다음 gateway 기동에 소실**

UI 에 적용 범위 안내(`title` 툴팁 + 헤더 문구)를 넣었으나, **되돌리기 수단은 없다**
(current_value 는 이력을 남기지 않는다). 운영 문서에 명시가 필요하다.

---

## 7. 검증

```
./gradlew :hana-digitaltwin:compileJava   →  EXIT=0
npx tsc --noEmit                          →  변경 파일 에러 0
npm run build                             →  EXIT=0
```

> `Sidebar.tsx` TS2339 2건은 이번 변경과 무관한 기존 에러(해당 파일 미변경, git 확인).

### 스모크 항목 (미실시)

1. 기존 카테고리 스키마 조회 → 모든 태그가 `VIEW01` 로 표시되는지(빈칸 아님)
2. 스키마에서 태그 하나를 `AMQP` 로 저장 → 그 카테고리 전 장비의 해당 포인트 `data_source` 변경 확인
3. 소스 미지정 태그를 저장 → 매핑 화면에서 개별 지정한 값이 **유지**되는지 (핵심 회귀 항목)
4. 신규 태그 추가 → 생성된 포인트에 소스가 찍히는지
5. 태그 이름 변경 → 소스가 유지/적용되는지
6. gateway 재기동 → `[Snapshot] 전량 발행 제외 N대` 가 AMQP/DERIVED 장비 수만큼 늘어나는지

---

## 8. 후속 항목

- **운영 문서에 명시 필요**: ①혼합 장비 금지(한 장비의 포인트는 한 소스에서만) ②스키마 소스 변경은 카테고리 전체에 적용되며 되돌릴 수 없음
- **②③ 후속은 여전히 미착수** — uuid 를 `property_info` → `ref_device_code` 로 이전, 통계 포인트 정식 등록.
  이제 스키마에서 소스를 찍을 수 있어 안전하게 진행 가능하다
- `DeviceRegistForm.tsx` 는 미변경 — 장비 등록 화면에서 포인트별 소스를 노출할지는 미정
  (스키마 기반이면 자동으로 따라가므로 불필요할 가능성이 높다)
