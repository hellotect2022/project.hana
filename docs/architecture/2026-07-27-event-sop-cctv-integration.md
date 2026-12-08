# 이벤트 출력 채널 (SOP · CCTV · 알림 · SMS) 통합 설계

- 작성일: 2026-07-27
- 상태: 설계 확정안 (사용자 결정 반영) — 구현은 별도 승인 게이트
- 관련: `2026-07-24-sop-template-spec-v2.md`(SOP SDUI), `2026-07-24-sop-server-domain-design.md`(SOP JSONB/런타임), `2026-07-01-alarm-policy-redesign.md`(알람 정책)

---

## 0. 목표

1. **장비 기준 포인트별로 이벤트를 설정**할 수 있다.
2. 이벤트 발생 시 알림 방식을 **조합 가능한 출력 채널**로 지정한다 —
   기본 알림 / SOP / CCTV / SMS 등을 **레벨별로 켜고 끌 수 있어야 한다.**
   (기존의 단일 `displayType`(SIMPLE/SOP)로는 표현 불가.)

CCTV는 SOP 종속이 아니라 **독립 출력 채널**이다. 알림만 있는 이벤트에도 CCTV를 얹을 수 있다.

## 1. 확정 결정 (사용자)

| 항목 | 결정 |
|---|---|
| 클라이언트 | **Unity 관제 클라이언트** — RTSP 직접 소비 → 스트리밍 게이트웨이 불필요 |
| 출력 단위 | **레벨별**(`AlarmPolicyLevel`) 출력 세트 — 주의/경계/심각 에스컬레이션 |
| config 저장 | **`outputs` JSONB 한 컬럼** (채널→config), SOP body와 동일 JSONB 스타일 |
| SMS 등 서버채널 | **채널 슬롯만 설계** — 이번 구현은 NOTIFY/SOP/CCTV(표시). SMS/EMAIL/BROADCAST 연동은 후속 Loop |

## 2. 현재 모델 (실측)

- `AlarmPolicy`: `scope(CATEGORY/DEVICE) + category_id + device_id + tag_name(포인트) + point_type`
  → **요건 1(장비별·포인트별)은 이미 구조 존재.** scope=DEVICE + tag_name = "이 장비의 이 포인트".
- `AlarmPolicy.displayType`(SIMPLE/SOP) + `sop_template_id` → **단일 출력.** 교체 대상.
- `AlarmPolicyLevel`(주의/경계/심각): 레벨별 `thresholdValue/icon/effect/displayOrder` 이미 보유
  → **레벨별 출력을 얹을 자리가 이미 있음.**
- `AlarmEvent`(hana-common): `deviceId/tagName/level/displayType/sopTemplateId` 를 websocket으로 전달.
- CCTV: `tbl_device_cctv_mapping(device_id ↔ cctv_id)`, 스트림은 `tbl_device.property_info(jsonb) → CctvProperty(main_url/sub_url/user_id/password)`. 순서 컬럼 없음.
- `EventInstanceService.getDisplay()`에 CCTV(`GRID_8` 빈 리스트)·SOP(null) stub만 존재.

## 3. 출력 채널 taxonomy

| 종류 | 채널(`OutputChannel`) | 실행 주체 | config |
|---|---|---|---|
| **클라이언트 표시** | `NOTIFY` (기본 팝업/토스트) | Unity 렌더 | — |
| | `SOP` | Unity 렌더 | `templateId` |
| | `CCTV` | Unity 렌더 | `source(DEVICE_MAPPING), limit(8)` |
| **서버 사이드 액션**(슬롯) | `SMS` | 백엔드 발송 | `recipientGroupId, templateId` |
| | `BROADCAST` / `EMAIL` (후속) | 백엔드 | … |

- 표시 채널: Unity가 어떤 패널을 열지 지시. 무거운 데이터(SOP body, CCTV URL)는 조립 API로.
- 서버 채널: 백엔드가 이벤트 시 즉시 실행(발송). 클라이언트 페이로드에 안 실림.

## 4. 스키마 변경 — `AlarmPolicyLevel.outputs` (JSONB)

레벨마다 출력 세트를 JSONB 한 컬럼에 저장. 타입드 모델(SopTemplateBody와 동일 패턴, `@JsonInclude(NON_NULL)`):

```json
"outputs": {
  "notify": { "enabled": true },
  "sop":    { "enabled": true, "templateId": 2 },
  "cctv":   { "enabled": true, "source": "DEVICE_MAPPING", "limit": 8 },
  "sms":    { "enabled": false, "recipientGroupId": null, "templateId": null }
}
```

타입드 모델(초안):
```
record OutputSpec(NotifyOutput notify, SopOutput sop, CctvOutput cctv, SmsOutput sms)
  NotifyOutput(boolean enabled)
  SopOutput   (boolean enabled, Long templateId)
  CctvOutput  (boolean enabled, CctvSource source, Integer limit)   // source=DEVICE_MAPPING 기본
  SmsOutput   (boolean enabled, Long recipientGroupId, Long templateId)   // 슬롯(미구현)
enum OutputChannel { NOTIFY, SOP, CCTV, SMS, BROADCAST, EMAIL }
enum CctvSource   { DEVICE_MAPPING, EXPLICIT }
```

- 채널은 세트에 최대 1회 → **키드 레코드**(맵 아님)로 각 채널 config를 명확히.
- `enabled=false`거나 키 없음 = 미사용.

### 4.1 `displayType` / `sop_template_id` 정리
- `AlarmPolicy.displayType`·`sop_template_id`는 **제거(또는 파생값化)**. SOP 지정은 `level.outputs.sop.{enabled,templateId}`로 이동.
- 파생: `displayType==SOP` ≡ 켜진 레벨 중 `sop.enabled==true` 존재. 하위호환 필요 시 읽기 전용 파생 프로퍼티로 유지.
- 데이터 마이그레이션: 기존 policy의 `sop_template_id`를 각 레벨 `outputs.sop`로 이관(현 데이터 소량).

## 5. 실시간 계약 변경 — `AlarmEvent`

`displayType`+`sopTemplateId` → **resolved 출력**으로:
- `displayOutputs`: 발생 레벨에서 켜진 **표시 채널** 리스트 (`["NOTIFY","SOP","CCTV"]`).
- `sopTemplateId`: SOP 켜졌을 때만 (조립용 ref). CCTV는 `deviceId`만으로 조립되므로 ref 불필요.
- 서버 채널(SMS 등)은 백엔드가 실행 → 클라이언트 페이로드 미포함.

실시간은 **얇게** 유지, 무거운 조립은 §6.

## 6. 흐름

```
이벤트 발생 → 레벨 L 판정
  → 정책 레벨 L 의 outputs 로드
  → 서버 채널 즉시 실행 (SMS/BROADCAST … : 후속)
  → websocket 얇은 알림: { eventId, deviceId, level, displayOutputs:["NOTIFY","SOP","CCTV"], sopTemplateId? }
  → Unity가 GET /api/event/{eventId}/display 호출
     → 켜진 표시 채널만 조립: sop{...}|null, cctv{...}|null
```

`EventInstanceService.getDisplay()` stub이 조립 지점. (신규 아키텍처 아님, 구멍 메우기.)

## 7. 화면 조립 API (초안)

`GET /api/event/{eventId}/display` (인증)
```json
{
  "eventId": 123, "deviceId": 456, "level": "CRITICAL",
  "outputs": ["NOTIFY", "SOP", "CCTV"],
  "sop": {
    "instanceId": 789, "templateId": 2, "templateCode": "FIRE_DETECT",
    "currentStepNo": 1, "structure": { "version": 2, "steps": [ /* 스냅샷 */ ] }
  },
  "cctv": {
    "layout": "GRID_8", "count": 8,
    "cameras": [ { "cctvId": 501, "name": "1층 로비", "order": 1,
                   "mainUrl": "rtsp://.../main", "subUrl": "rtsp://.../sub",
                   "credential": { "userId": "admin", "password": "***" },
                   "floorId": 3, "floorName": "1F" } ]
  }
}
```
- `sop`/`cctv`는 해당 채널이 꺼져 있으면 `null`.
- SOP: `sopTemplateId` → `SopInstance(eventId)` **get-or-create**(멱등, `uk_sop_instance_event`).
- CCTV: `deviceId` → 매핑 → CctvProperty. `layout`은 **카메라 개수로 파생**(1→GRID_1, 2~4→GRID_4, 5~6→GRID_6, 7~8→GRID_8, 9→GRID_9), `limit`(기본 8) cap.

## 8. CCTV 조립 + 매핑 순서

- `resolveCctvForDevice(deviceId, limit)`: `tbl_device_cctv_mapping` → cctv Device 목록 → `CctvProperty(main_url/sub_url/user_id/password)` + 위치(기존 `DeviceCctvMappingRepository.findByDeviceId` 재활용).
- **DB 변경**: `tbl_device_cctv_mapping`에 `sort_order`(int, default 0)[+선택 `is_primary`] 추가 → 8분할 배치 결정성. 미지정 시 매핑 PK 순(무중단). 정식 CREATE DDL 없이 ddl-auto 자동생성 상태 → 명시 마이그레이션으로 정식화 권장.
- 자격증명: Unity RTSP 인증용. 인증된 조립 API로만 전달. (A) `credential{userId,password}` 분리(권장) / (B) `rtsp://user:pass@host` 사전조합 — §10 확인.

## 9. 요건 1 (장비별·포인트별 설정) — 이미 지원

- `AlarmPolicy` scope=DEVICE + `device_id` + `tag_name`(포인트) 로 포인트별 정책 표현 가능. 스키마 추가 불필요.
- UX 흐름: 장비 선택 → 포인트(tag) 목록(Loop 08 point-mapping 재활용) → 포인트별 정책(조건 + 레벨 + outputs) 등록.

## 10. 확인 필요 (구현 전 확정)

1. **eventId 출처**: 조립 API가 읽을 이벤트 레코드가 `tbl_event_instance`인지 `tbl_alarm_history`인지, websocket `AlarmEvent` 식별자와 이 `eventId`의 매핑. (현재 `EventInstanceService.create`를 이벤트 흐름에서 호출하는 코드 미확인 — 영속 갭 가능성.)
2. **자격증명 전달 방식**: §8 (A)/(B).
3. **레벨 default vs override**: 레벨별 outputs를 매번 전부 지정 vs 정책 default + 레벨 override(입력 편의). 우선 레벨별 전체 지정으로 단순화, UI 복제 지원.
4. **CCTV 개수 정책**: 매핑 8개 미만/초과 시 빈칸/우선순위 cap.

## 11. 구현 작업 목록 (승인 후, Loop 분할)

| # | 영역 | 작업 | 담당 |
|---|---|---|---|
| A | 백엔드 | `OutputSpec` 타입드 모델 + `OutputChannel/CctvSource` enum (hana-digitaltwin) | spring-backend |
| B | DB/엔티티 | `AlarmPolicyLevel.outputs`(jsonb) 추가, `AlarmPolicy.displayType/sop_template_id` 정리 + 데이터 이관 | database-agent |
| C | 계약 | `AlarmEvent` `displayType/sopTemplateId` → `displayOutputs` (hana-common) | spring-backend |
| D | hana-event | 평가기: 레벨 outputs 로드 → 서버채널 실행 훅(SMS 슬롯) + `displayOutputs` emit | spring-backend |
| E | DB | `tbl_device_cctv_mapping` `sort_order`(+`is_primary`) 마이그레이션 | database-agent |
| F | 백엔드 | `resolveCctvForDevice` + `EventInstanceService.getDisplay()` 구현(SOP get-or-create + CCTV) | spring-backend |
| G | 백엔드 | `GET /api/event/{eventId}/display` 계약 확정/노출 | spring-backend |
| H | 프론트 | 정책 등록 UI에 레벨별 출력 채널 토글(알림/SOP/CCTV/SMS) | react-frontend |
| I | 계약 | Unity 팀에 조립 API(§7)·`displayOutputs` 공유 | integration |

## 12. 승인 게이트

본 문서는 설계(문서)까지. §11 코드/DB 변경은 §10 확인 완료 후 **수정 승인 요청서** → 승인 → 담당 AGENT 착수.

---

## 13. 이벤트 정본 일원화 (확정 — 사용자 승인 "만들어줘")

§10.1(eventId 출처)을 **`tbl_alarm_history`로 일원화**하여 확정한다.

### 13.1 세 테이블 역할 (실측 반영)
- **`tbl_alarm_history` = 이벤트 정본.** 이미 policy/level/device/tag/value/sop 필드 보유(엔티티 존재). **단, 현재 아무도 INSERT 안 함** — javadoc은 "event-server가 R2DBC로 write"라 하나 그 코드 없음. → 이번에 hana-event가 실제로 write.
- `tbl_device_event_history` = 원시 센서 로그(유지). **주의: 현재 `EventSnapshotService.insertEventHistory`가 ALARM DTO에서 `event.data()`(null) 역참조 → INSERT 깨짐. ALARM은 skip 하도록 가드.**
- `tbl_event_instance` = 실시간 흐름에서 미사용(수동 REST로만 생성). **폐기 후보** — 조립/SOP 진행상태는 alarm_history + SopInstance로 충분.

### 13.2 단일 eventId
- `tbl_alarm_history.alarm_id`(Long IDENTITY)를 **단일 eventId**로 사용 → UUID vs Long 불일치 해소.
- hana-event가 ALARM 확정 시 `alarm_history` INSERT `RETURNING alarm_id` → 그 id를 실시간 알림(`AlarmEvent.alarmId`)에 실어 클라이언트가 조립 API 호출.
- 조립 API 경로는 **`GET /api/alarm/history/{alarmId}/display`** (기존 alarm 도메인에 배치). (§7의 `/api/event/...`를 alarm 도메인으로 확정.)

### 13.3 가산(additive) 구현 전략 — 리스크 최소화
`displayType`/`sop_template_id`를 **당장 제거하지 않는다.** `outputs`(JSONB)를 **추가**하고, outputs가 있으면 우선, 없으면 기존 displayType/sopTemplateId로 폴백(하위호환). 레거시 컬럼 제거는 별도 **정리 루프**.
- 이유: `AlarmPolicyReader` SQL / `PolicyView` / `AlarmEvaluator` / `AlarmEvent` / `AlarmHistory`에 걸친 제거는 파급이 큼. 가산은 3모듈 컴파일 무중단.

### 13.4 확정 흐름
```
센서값 → AlarmEvaluator (deviceId,tagName) 매칭 → 레벨 판정
  → chosen level.outputs 해소 → AlarmEvent(outputs 포함)
  → AlarmEvaluationPipeline:
       (1) tbl_alarm_history INSERT (outputs 스냅샷) RETURNING alarm_id
       (2) AlarmEvent.alarmId 세팅
       (3) 서버채널 실행 훅 (SMS: 슬롯)
       (4) websocket 얇은 알림 emit { alarmId, deviceId, level, displayChannels }
  → EventSnapshotService: ALARM skip(가드), 원시로그만 유지
  → Unity: GET /api/alarm/history/{alarmId}/display
       → alarm_history 읽음 → outputs.sop? SopInstance(alarmId) get-or-create
                             → outputs.cctv? deviceId 매핑 CCTV 조립
```

### 13.5 구현 순서 (Loop 분할, 가산)
| Phase | 모듈 | 내용 |
|---|---|---|
| A | hana-common | `OutputSpec`+`OutputChannel`+`CctvSource`; `AlarmEvent`에 `outputs`,`alarmId` **추가**(기존 필드 유지) |
| B | digitaltwin 엔티티 | `AlarmPolicyLevel.outputs`(jsonb), `AlarmHistory.outputs`(jsonb) **추가** |
| C | hana-event | Reader outputs 파싱→`PolicyLevelView.outputs`; Evaluator가 chosen.outputs 세팅; **AlarmHistoryWriter**(R2DBC INSERT RETURNING); Pipeline 정본저장+alarmId+emit; SnapshotService ALARM skip 가드 |
| D | digitaltwin | 정책 create/update에 레벨별 outputs 입력; **조립 API** `GET /api/alarm/history/{alarmId}/display`(SOP get-or-create + CCTV) |
| E | DB | `tbl_device_cctv_mapping.sort_order`(+is_primary) 마이그레이션 + `resolveCctvForDevice` |
| F | 프론트 | 포인트별 임계값 화면(레벨별 출력 채널 토글) |
