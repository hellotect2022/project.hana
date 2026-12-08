# 작업 보고서 — 인프라 마스터 1차 구현 (설계 v2.2, 게이트 무관 범위)

- 작성일: 2026-08-27
- 승인: 계획서 `qa/change-requests/2026-08-27-device-infra-status-inheritance.md` + 사용자 "진행 ㄱㄱ"(관리자 인프라 코드 직접 등록 포함)
- 범위: DB 스크립트 · hana-common · hana-digitaltwin · 프론트 관리자 화면(에이전트 위임)
- **제외(2차, 게이트 대기)**: gateway vw_02 폴링 수집기 · event InfraStatusService(스냅샷 소비·reconcile) — vw_02 실스키마 확정 후

## 1. DB (수동 실행 필요)
`hana-digitaltwin/scripts/infra/2026-08-27-device-infra.sql`
- `tbl_device_infra`(ref_infra_code UNIQUE·network_state DEFAULT·active·properties jsonb) + `tbl_device_infra_history`(+인덱스)
- `tbl_device.infra_id` + **FK fk_device_infra(ON DELETE SET NULL)** + 인덱스
- `tbl_device_current_value.connection_state`(DEFAULT 'UNKNOWN')

## 2. hana-common (신규/이동)
- `constant/ConnectionState`(digitaltwin→common 이동, DB 문자열 동일) · `constant/InfraType`(REPEATER/NVR/VMS/MIDDLEWARE/ETC) · `dto/InfraStatus`(2차 Kafka 계약 선정의)

## 3. hana-digitaltwin
### 신규 infra 도메인
- `infra/entity/DeviceInfra` — 마스터 엔티티(스키마 정본은 수동 SQL)
- `infra/repository/DeviceInfraRepository` — 목록/카운트 + **autoAssignAll/ForDevices**(최빈+tie-break count DESC·code ASC, 공유제외 CSV, **infra_id NULL 만**) + 정합성(미매핑/다중 ref) 네이티브 쿼리
- `infra/dto/DeviceInfraDtos` — Request/Response/Mapping/AutoAssign/Consistency
- `infra/service/DeviceInfraService` — CRUD(ref 중복 검증)·매핑 지정/해제·자동 산정·정합성
  - **삭제 안전장치(3중)**: `delete()` 가 `clearInfraFromAllDevices(infraId)` 로 소속 장비 infra_id 를 **명시 NULL 처리한 뒤**
    인프라 행만 삭제(로그 남김). ① DB FK `ON DELETE SET NULL` ② 앱 레벨 명시 해제 ③ DeviceRepository 삭제 경로 부재 →
    **tbl_device 행은 어떤 경우에도 삭제되지 않음**(FK 미적용 DB 에서도 고아 참조 없음).
- `infra/api/DeviceInfraController` — `/api/device-infra` GET/POST/PUT/DELETE + `PUT /mapping` + `POST /auto-assign` + `GET /consistency` (Swagger 완비)
- **(추가) 인프라 기준 수동 매핑 API 4종**: `GET /{infraId}/devices`(소속 장비 목록) · `GET /{infraId}/candidates?keyword=`(비소속 검색, 최대 100, 타 인프라 소속 표시) · `POST /{infraId}/devices`(일괄 매핑 — 타 인프라 소속도 이동) · `POST /{infraId}/devices/remove`(일괄 해제). 리포지토리 bulkAssign/bulkUnassign + Mapped/Candidate 프로젝션. 컴파일 PASS.
### 기존 수정
- `Device`: `infraId`(Long, FK 컬럼) 추가 · `connectionState` @Deprecated(판독/쓰기 제외, 컬럼 유지)
- `DeviceCurrentValue`: `connectionState` 필드 추가(v2.1 — 상태는 상태 테이블에)
- `realtime/repository/DeviceCurrentValueRepository`(신규): 수동 통신상태 **타깃 upsert**(엔티티 save 금지 사유 주석 — points 경합) · 기존 행 updated_at 미변경(신선도 의미 보존)
- `DeviceResponse`: connectionState 소스 = **currentValue(없으면 UNKNOWN)** — 이미 로드되는 연관이라 추가 fetch 0 · `infraId` 필드 추가(계약 확장, 프론트 무해)
- `DeviceUpdateRequest`: `infraId` 추가(null=미변경; 해제는 매핑 API)
- `DeviceService`: ① infraId 반영 ② **PATCH 가드** — infra 소속 장비의 connectionState 수동 변경 거부 ③ 미소속 장비는 cv 타깃 upsert ④ `updateDevicePointRefMappings` 끝 **자동 산정 훅**(리매핑 장비 중 NULL 만) ⑤ @Slf4j 추가

## 4. 프론트 (react-frontend-agent 완료)
- 신규: `services/deviceInfraService.ts`(7개 API 클라이언트·타입·INFRA_TYPE_LABEL·쿼리키, CONNECTION_STATE_LABEL 재사용) ·
  `components/modal/infra/DeviceInfraForm.tsx`(등록/수정 겸용 — **ref 코드 직접 입력**, "" 전송=해제 시맨틱 명기) ·
  `components/modal/infra/DeviceInfraConsistencyModal.tsx`(미매핑/다중 ref 두 표) ·
  `pages/infra/DeviceInfraManagePage.tsx`(타입 필터·StateBadge 네트워크상태·자동산정 버튼·정합성 리포트·수정/삭제)
- 수정: `constants/menuData.tsx` — "장비 관리 > 인프라 관리"(`/device/infra`) 등록(AppRouter 는 menuData 로 자동 라우팅이라 무수정)
- **(추가) `components/modal/infra/DeviceInfraMappingModal.tsx`** — 인프라 기준 수동 매핑 2패널 모달(DeviceCctvMappingModal 패턴 준용):
  좌 "매핑된 장비"(전체선택·다중선택 → 선택 해제) / 우 "장비 추가"(키워드 검색 → 후보 다중선택 → 선택 추가,
  타 인프라 소속은 `현소속명 + 이동됨` 배지 + 이동 확인 모달). 성공 시 `DEVICE_INFRA_QUERY_KEY` 프리픽스 1회 invalidate 로
  매핑목록·후보·인프라목록(mappedDeviceCount)·정합성 동시 갱신.
- `DeviceInfraManagePage`: 각 행 관리 셀에 **[장비 매핑]** 버튼 → 위 모달(wide+hideFooter).
- 서비스 함수 총 11개(1차 7 + 매핑 4: mapped/candidates/bulkAssign/bulkUnassign, affectedCount 언랩).
- 미사용 보관: `setDeviceInfraMappingAPI`(PUT /mapping, 단건) — 장비 상세 폼 인프라 드롭다운(후속)에서 소비 예정
- 에러 처리: 중복 ref 400 등 서버 에러는 전역 api 에러 모달 단일 표시(폼 자체 onError 생략)

## 검증
- `:hana-common :hana-digitaltwin :hana-event :hana-gateway compileJava` **전부 PASS(EXIT 0)** — enum 이동 파급 포함.

## 실행 전/스모크
1. **SQL 선실행 필수**(FK·UNIQUE·DEFAULT는 ddl-auto 소급 불가) → digitaltwin 기동.
2. 인프라 등록(ref 코드 입력·중복 400) → 자동 산정(assignedCount) → 정합성 리포트 확인.
3. 미소속 장비 connectionState PATCH → cv 반영·배지 표시 / 소속 장비 PATCH → 400 거부.
4. 목록 응답 infraId·connectionState(UNKNOWN 폴백) 확인. 값 upsert 가 connection_state 미접촉 확인.
