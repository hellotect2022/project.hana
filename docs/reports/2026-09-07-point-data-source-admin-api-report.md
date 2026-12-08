# 작업 보고서 — 포인트 원천 소스(`data_source`) 관리자 API 노출

- **일자**: 2026-09-07
- **담당**: spring-backend-agent (hana-common · hana-digitaltwin)
- **승인**: 사용자 승인 완료 ("2,3 말고 먼저 진행해줘")
- **상태**: 백엔드 적용 완료 / 3개 모듈 컴파일 PASS / **프론트 미착수 · 실기동 스모크 미실시**
- **선행**: [data_source 플래그 도입](2026-09-07-point-data-source-flag-report.md)

---

## 1. 목적

선행 작업으로 `tbl_device_point.data_source` 컬럼과 gateway 게이팅은 들어갔으나,
**관리자 화면에서 이 값을 보거나 지정할 방법이 없었다**(SQL 직접 수정만 가능).
포인트 관리 표면에 노출한다.

---

## 2. 핵심 설계 — `null` 은 "변경 없음"이지 "비우기"가 아니다

수정 요청에서 `dataSource` 가 null 이면 **기존 값을 유지한다.**

`refDeviceCode`/`refPointCode` 는 null 이면 지우는데, `dataSource` 만 다르게 처리하는 이유:

> 이 필드를 모르는 **기존 프론트**가 매핑을 저장하면 요청 본문에 `dataSource` 가 없다.
> null=비우기로 처리하면 그 순간 `AMQP`/`DERIVED` 지정이 지워지고,
> 해당 포인트가 `VIEW01` 로 간주되어 **gateway 발행 대상이 되며 값이 null 로 덮인다.**

되돌리려면 `"VIEW01"` 을 명시적으로 보낸다. 엑셀도 동일하다 — 컬럼이 없거나 셀이 비면 유지.

---

## 3. 변경 내용

### 3-1. 신규

| 파일 | 내용 |
|---|---|
| `device/dto/PointDataSourceResponse.java` | `{code, label}` — 드롭다운 선택지 |

### 3-2. 수정

| 파일 | 내용 |
|---|---|
| `hana-common/constant/PointDataSource.java` | 한글 `label` 추가 (`AssetType`·`ZoneSystemType` 과 동일 패턴) |
| `device/dto/DevicePointResponse.java` | `dataSource`, `dataSourceLabel` 노출 |
| `device/dto/DevicePointMappingItemResponse.java` | `dataSource`, `dataSourceLabel` 노출 |
| `device/dto/DevicePointRefMappingRequest.java` | `dataSource` 추가 + **기존 3-인자 생성자 호환 유지** |
| `device/dto/DevicePointRegisterItem.java` | `dataSource` 추가 (장비 등록 시 포인트 생성) |
| `device/service/DeviceService.java` | `updateDevicePointRefMappings` 적용(null=유지) · `saveDevicePoints` 적용 · 미정의 값 예외 |
| `device/service/DevicePointMappingExcelService.java` | 템플릿 12번째 컬럼 · 업로드 **선택 컬럼** 처리 · 미정의 값은 행 단위 실패 |
| `device/api/DeviceController.java` | `GET /api/device/points/data-sources` |

### 3-3. 선택지

| code | label |
|---|---|
| `VIEW01` | 뷰01 (XN 관제점) |
| `VIEW02` | 뷰02 (중계기 상태) |
| `MODBUS` | Modbus 수집 |
| `TCP` | TCP 수집 |
| `AMQP` | RabbitMQ 수신 |
| `MANUAL` | 수동 입력 |
| `DERIVED` | 파생·집계값 |
| `COMMAND` | 제어 전용 |

---

## 4. API

### 조회 (드롭다운)

```
GET /api/device/points/data-sources
→ data: [ { "code": "AMQP", "label": "RabbitMQ 수신" }, ... ]
```

### 매핑 수정

```
PUT /api/device/points/ref-mapping
[
  { "pointId": 1, "refDeviceCode": "ABC", "refPointCode": "T1", "dataSource": "VIEW01" },
  { "pointId": 2, "refDeviceCode": "uuid-x", "refPointCode": "pir_accumulation", "dataSource": "AMQP" },
  { "pointId": 3, "refDeviceCode": null, "refPointCode": null }
]
```
3번은 `dataSource` 를 안 보냈으므로 **기존 소스가 유지**된다.

### 목록 조회

`GET /api/device/{deviceId}/points`, `GET /api/device/points/mapping` 응답에
`dataSource`(코드) + `dataSourceLabel`(한글)이 추가됐다. **기존 필드는 그대로**라 하위호환이다.

### 엑셀

- 템플릿에 `data_source` 컬럼 추가(12번째)
- 업로드는 **선택 컬럼** — 없거나 비면 유지. 기존 양식 그대로 올려도 동작
- 미정의 값은 해당 행만 실패 처리 (`지원하지 않는 data_source 입니다: XXX`)

---

## 5. 검증

```
./gradlew :hana-common:compileJava :hana-digitaltwin:compileJava :hana-gateway:compileJava
  →  EXIT=0
```

### 스모크 항목 (미실시)

1. `GET /api/device/points/data-sources` 8건 반환
2. 기존 프론트로 매핑 저장 → `data_source` 가 **유지**되는지 (지워지면 안 됨)
3. `dataSource: "AMQP"` 저장 → 목록 조회에 반영, gateway 재기동 시 `[Snapshot] 전량 발행 제외 N대` 증가
4. 잘못된 값(`"XXX"`) 저장 시 400 + 메시지
5. 구버전 엑셀(11컬럼) 업로드 정상 동작
6. 신규 템플릿 다운로드 → `data_source` 채워서 업로드 → 반영

---

## 6. 프론트 변경 (`05-06.hanadream_web_new`) — 사용자 지시로 함께 수행

> 원래 `react-frontend-agent` 영역이나, 사용자가 "프론트 수정도 해줘"로 직접 지시해 같은 Loop 에서 처리했다.

| 파일 | 내용 |
|---|---|
| `src/services/deviceService.ts` | `fetchPointDataSourcesAPI()` + `POINT_DATA_SOURCE_QUERY_KEY` 추가. `saveDevicePointRefMappingAPI` JSDoc 에 "null=변경 없음" 명시 |
| `src/pages/device/DevicePointMappingPage.tsx` | "원천 소스" 컬럼 + 셀렉트박스, draft/dirty 판정에 반영, 저장 시 전송 |
| `src/components/modal/device/DeviceDetailModal.tsx` | 포인트 목록에 "원천 소스" 읽기전용 컬럼 |

### 화면 규칙 — `null` 은 `VIEW01` 로 표시

서버가 미지정을 `VIEW01` 로 취급하므로 화면도 동일하게 보여준다
(`DEFAULT_DATA_SOURCE = "VIEW01"`, `normDataSource()`). 빈칸으로 두면 관리자가 실제 동작과
다르게 이해한다.

### 저장은 항상 명시적으로 보낸다

`dirtyRows` 전송 시 `dataSource` 를 **항상 실어 보낸다.** 서버가 null 을 "변경 없음"으로
처리하므로, 사용자가 `AMQP` → `VIEW01` 로 되돌린 경우를 반영하려면 코드를 보내야 한다.

### 검증

```
npx tsc --noEmit   →  변경 파일 에러 0
npm run build      →  EXIT=0 (✓ built in 9.40s)
```

> `Sidebar.tsx` 의 TS2339 2건은 **이번 변경과 무관한 기존 에러**다(해당 파일 미변경, git 확인).

---

## 7. 후속 항목

### 7-1. 이제 가능해진 후속 (미착수)

- **③ 통계 포인트 정식 등록** — `inspect_req_cnt`/`clean_req_cnt` 를 `data_source='DERIVED'` 로 등록. 코드 변경 없음
- **② uuid 이전** — `property_info.sensor_uuid`/`button_uuid` → `ref_device_code` + `data_source='AMQP'`.
  `BoothMappingCache` 조회 경로 변경 필요

### 7-2. 미결

- `DevicePointSchemaSyncService`(카테고리 스키마 → 포인트 자동 생성)는 `data_source` 를 지정하지 않는다.
  스키마로 생성된 포인트는 null(=VIEW01)이 된다. AMQP/DERIVED 장비는 **카테고리 스키마를 비워두거나**,
  `PointSchemaDefinition` 에 소스 필드를 추가해야 한다
- 운영 문서에 **혼합 장비 금지** 규칙 명시 필요 (선행 보고서 §5)
