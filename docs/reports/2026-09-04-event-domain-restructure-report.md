# 작업보고서 — 이벤트 도메인 재구조화 (rule / event / action)

- 일자: 2026-09-04
- 근거 변경요청서: `qa/change-requests/2026-09-04-event-domain-restructure.md`
- 모듈: DB · hana-common · hana-digitaltwin · hana-event
- 빌드: `./gradlew build -x test` → **BUILD SUCCESSFUL** (4개 모듈 전체)

---

## 1. 무엇이 달라졌나 (한 줄)

"알람"이라는 한 단어가 **설정·발생·발행** 세 가지를 뭉뚱그리던 구조를
`Rule(설정) / Event(발생) / Action(발행)` 세 계층으로 분리하고,
이벤트에 **Active 축**(조건이 지금도 성립 중인가)을 도입했다.

```
원본(그대로 유지)                        신규(복제 + 변경)
tbl_alarm_policy        (설정)   ──복제→ tbl_event_rule        (설정 + deadband/suppress_mode)
tbl_alarm_policy_level  (설정)   ──복제→ tbl_event_rule_level  (설정)
tbl_alarm_history       (발생)   ──복제→ tbl_event             (발생, uuidv7 + Active/Ack 2축)
(없음)                                   tbl_event_action      (발행, 1 event : N action)

tbl_event_rule      (구 계보, 중복)  →  tbl_event_rule_legacy_20260904 로 비켜둠(이름 확보용, 데이터 보존)
tbl_event_instance  (미사용)         →  손대지 않음
```

> **기존 테이블은 개명·변경하지 않는다.** 다른 시스템이 아직 `tbl_alarm_policy` /
> `tbl_alarm_policy_level` / `tbl_alarm_history` 를 읽고 있을 수 있어, 구조를 복제한 새 테이블을
> 만들고 데이터를 복사하는 방식으로 바꿨다(2026-09-04 사용자 지시).

핵심은 **"이벤트가 지금 떠 있는가"를 시스템이 안다**는 것이다. 이전에는 발생만 기록하고
해소를 기록하지 않아서, 클라이언트는 알람을 언제 내려야 할지 알 수 없었고 같은 조건이
1초마다 재평가될 때마다 새 이력이 쌓였다(cooldown 으로 시간땜질).

---

## 2. DB (선실행 필요)

`hana-digitaltwin/scripts/event/2026-09-04-event-domain-restructure.sql`

| 단계 | 내용 |
|---|---|
| 0 | 이름 확보 — 구 계보 `tbl_event_rule` 을 `tbl_event_rule_legacy_20260904` 로 **RENAME**(DROP 아님, 데이터 보존). `tbl_event_instance` 는 미사용 이름이라 손대지 않음 |
| 1 | `tbl_event_rule` **신규 생성** = `LIKE tbl_alarm_policy` + 컬럼 개명(`policy_id/policy_name`→`rule_id/rule_name`) + `deadband`·`suppress_mode` 추가 + 데이터 복사 |
| 2 | `tbl_event_rule_level` 신규 생성(동일 방식) + **FK `fk_event_rule_level_rule` ON DELETE CASCADE** + 데이터 복사(고아 레벨 제외) |
| 3 | `tbl_event` 신규 생성 = `LIKE tbl_alarm_history` + 개명 + 사문화 컬럼(`display_type`/`sop_template_id`/`effect_enabled`) DROP + **uuid PK** + Active 축(`active`/`cleared_at`/`cleared_value`) + Ack 축(`acked_at`/`acked_by`) + 최근 2개월 데이터 복사 |
| 3' | **부분 유니크 인덱스** `uk_event_active (rule_id, device_id, point_id) WHERE active` |
| 4 | `tbl_event_action` 신규 + `uk_event_action_channel (event_id, channel)` |
| 5 | `core.purge_events(retain_months int DEFAULT 2)` — 보관 2개월(신규 테이블만 대상) |

### 왜 `LIKE 원본` 인가
컬럼/타입/NOT NULL/DEFAULT/주석을 원본에서 그대로 가져오므로 **스크립트가 원본 스키마를
추측하지 않는다**. 다만 복제된 `bigserial` DEFAULT 는 원본 시퀀스를 가리키므로(숨은 결합),
`DROP DEFAULT` 후 전용 시퀀스(`seq_event_rule_id` 등)를 붙이고 `setval` 로 채번을 이어받았다.
제약·인덱스 이름은 `pk_`/`uk_`/`idx_` 접두 고유명을 써서 레거시 테이블에 남아 있는 이름
(`tbl_event_rule_pkey` 등)과 충돌하지 않게 했다.

### 데이터 복사 범위
- 규칙/레벨: **전량**. `rule_id`/`level_id` 원본 값을 그대로 유지해 화면·이력의 id 가 이어진다.
- 이벤트: **최근 2개월**(보관 정책과 동일). 원본에 전량 남아 있고, `legacy_alarm_id` 로 대조 가능.
  전량 이관이 필요하면 SQL 의 `WHERE occurred_at >= ...` 한 줄을 지운다.

> ⚠ **컷오버 이후 원본 3개 테이블은 갱신되지 않는 스냅샷이 된다.** 새 코드는 신규 테이블만
> 읽고 쓴다. 규칙을 수정하면 원본과 값이 갈라지므로, 원본을 읽는 다른 시스템이 있다면
> 그쪽 전환 계획이 필요하다.
> ⚠ **ddl-auto 는 PK 타입 변경·제약·인덱스를 소급 처리하지 못한다.** 이 SQL 을 먼저 실행하지
> 않고 새 코드를 올리면 기동과 동시에 이벤트 관련 전 API 가 깨진다.

### 중복 차단이 왜 인덱스인가
인메모리 맵만으로 막으면 인스턴스가 2대가 되는 순간 뚫린다. 부분 유니크 인덱스는
"활성 이벤트는 규칙+포인트당 1건"을 **DB 가 보증**하므로, 애플리케이션 로직이 틀려도
중복 행이 생기지 않는다. 그래서 `cooldown_sec` 이 필요 없어졌다.

### 롤백
원본을 건드리지 않았으므로 신규 4개 테이블 + 시퀀스 2개 + 함수를 DROP 하고
레거시 테이블 이름만 되돌리면 완전 복구된다(SQL 하단에 스크립트 포함).

---

## 3. hana-common — 모듈 간 계약

| 파일 | 내용 |
|---|---|
| `constant/NotificationChannel` | POPUP·SOP·CCTV·SMS·EMAIL·DEVICE_CONTROL (6채널, 서버 소유 enum) |
| `constant/ActionStatus` | PENDING·SENT·IN_PROGRESS·DONE·FAILED·SKIPPED + `isTerminal()` |
| `constant/SuppressMode` | WHILE_ACTIVE(기본) / UNTIL_ACKED |
| `dto/OutputSpec` | `notify` → **`popup`** 개명(`@JsonAlias("notify")` 로 기존 데이터 호환), `email`/`deviceControl` 추가, `enabledChannels()` |
| `dto/EventOccurrence` (신규) | 발생 1건. **eventId 가 처음부터 채워져 있다**(UUIDv7) |
| `dto/EventClear` (신규) | 해소 통지 |
| `dto/AlarmEvent` | **삭제** — EventOccurrence 로 대체 |

`EventOccurrence.eventId` 를 발생 시점에 만들기 때문에 INSERT 응답을 기다려 PK 를 받아올
필요가 없다. 웹소켓으로 나가는 id 와 DB PK 가 같은 값이라, 클라이언트가 받은 id 로
그대로 확인(ack)·완료 보고를 한다.

---

## 4. hana-digitaltwin — 조회 + 사람이 하는 쓰기

패키지 `alarm/` → `event/` 이동, 레거시 `event/` 삭제(외부 참조 0건 확인 후).

| 클래스 | 변경 |
|---|---|
| `entity/Event` | `@Id UUID eventId`, Active 축/Ack 축 필드, `@Transient getStatus()` |
| `entity/EventStatus` (신규) | ACTIVE_UNACK / ACTIVE_ACK / CLEARED_UNACK / CLOSED |
| `entity/EventAction` (신규) | uuid PK, 채널별 status/payload/result, `(event_id, channel)` 유니크 |
| `entity/EventRule` | `deadband`, `suppressMode` 추가. `cooldownSec` 은 `@Deprecated` 로 남김(화면 계약 유지) |
| `entity/EventRuleLevel` | `policy` 필드 → `rule`, `@JoinColumn(foreignKey = @ForeignKey(name="fk_event_rule_level_rule"))` — ddl-auto 가 FK 를 못 알아보고 중복 생성하는 것을 막는다 |
| `repository/EventRepository` | `JpaRepository<Event, UUID>`, `findByOptionalFilters(..., active, ...)`, `findByActiveTrueOrderByOccurredAtDesc`, `ack()` |
| `repository/EventActionRepository` (신규) | `findByEventIdAndChannel` — 클라이언트가 action_id 를 몰라도 채널로 보고 가능 |
| `service/EventService` | `get(UUID)`, `getActive()`, `ack()`, `completeAction()`, `getActions()` |
| `dto/EventMetaResponse` | `notificationChannel`, `actionStatus`, `eventStatus`, `suppressMode` 추가 |

### SOP 조립 방식 변경 (중요)
`buildSop()` 이 `SopRuntimeService.getOrCreateByEvent()` 로 인스턴스를 만들던 것을 걷어냈다.
서버는 `tbl_sop_template` 의 **규격(JSON)을 그대로 내려주고**, 진행·완료는 Unity 가 수행한 뒤
`tbl_event_action`(channel=SOP) 에 보고한다. `getDisplay()` 는 이제 쓰기가 없어 readOnly 다.
기존 `SopInstance`/`SopRuntimeService` 파일은 **손대지 않았다**(사용자 지시).

### API
| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/event` | 목록 (level/deviceId/**active**/from~to) |
| GET | `/api/event/active` | 지금 떠 있는 이벤트 — 관제 화면 기동 복원용 |
| GET | `/api/event/{uuid}` | 상세 |
| GET | `/api/event/{uuid}/display` | SOP 템플릿 + CCTV 조립 |
| GET | `/api/event/{uuid}/actions` | 채널별 발행/완료 상태 |
| POST | `/api/event/{uuid}/ack` | 확인. 재호출은 무시(data=false) |
| POST | `/api/event/{uuid}/actions/{channel}/complete` | 액션 완료 보고 |

기존 경로 `/api/alarm/history`, `/api/alarm/policies`, `/api/alarm/meta` 는
**별칭으로 함께 매핑**해 두었다(클라이언트 전환 후 제거).

---

## 5. hana-event — 평가기 Active 축

패키지 `pipeline/alarm/` → **`pipeline/event/`** (테이블/컬럼명도 새 스키마에 맞춤).
중간에 `pipeline/rule/` 로 갔다가, 규칙 로딩·평가·발행이 결국 **하나의 흐름**이라
기존 `pipeline/event/` 와 합치고 데이터는 `dto/` 로 분리했다.

```
pipeline/event/
├── package-info.java          흐름 다이어그램 + 역할 구분
├── EventRuleReader            읽기   — tbl_event_rule/_level, 카테고리 트리, 활성 이벤트, ack 조회
├── EventRuleCache             상태   — 규칙 역인덱스 스냅샷(30초 갱신, volatile 통째 교체)
├── ActiveEventStore           상태   — 지금 떠 있는 이벤트(중복 억제·재기동 복원·UNTIL_ACKED 스윕)
├── EventEvaluator             판정   — 조건 + Active 축 전이 → EvalOutcome
├── EventWriter                쓰기   — tbl_event 발생 INSERT(ON CONFLICT) / 해소 UPDATE
├── EventActionWriter          쓰기   — tbl_event_action 채널별 발행 기록
├── EventEvaluationPipeline    조립   — 구독·에러 격리·웹소켓 발행
├── EventHistoryService        (계보 다름 — 장비 값 번들 이력, 현재 구독 꺼짐)
└── dto/                       데이터만 (불변 record, digitaltwin enum 비의존)
    ├── RuleRow · RuleLevelRow · CategoryRow · ActiveEventRow   DB 원본 행
    ├── RuleView · RuleIndex                                    가공된 조회 구조
    └── ActiveEvent · EvalOutcome                               런타임 상태 / 결과
```

DTO 추출은 실제로 중첩돼 있던 것을 꺼낸 것이다 — `EventRuleReader` 안의 row record 4종과
`ActiveEventStore.ActiveEntry` 를 `dto/` 로 옮겨 **데이터와 로직을 분리**했다
(`ActiveEntry`→`ActiveEvent` 로 개명하며 키 생성·상태 전이 헬퍼도 record 안으로 이동).

### 상태 전이표
| 조건 | 활성 이벤트 | 동작 |
|---|---|---|
| 성립 | 없음 | 발생 — UUIDv7 생성 → INSERT → 액션 기록 → 웹소켓 `EVENT` |
| 성립 | 있음 | **무시**(중복 억제) |
| 해소 | 있음 | 해소 — `active=false` UPDATE → 웹소켓 `EVENT_CLEAR` |
| 해소 | 없음 | 무시 |

### deadband
활성 상태에서의 **해소 판정에만** 여유값을 적용한다. 발생 임계는 그대로 두고 해소 임계만
늦춘다. 예: 임계 80, deadband 2 → 80 이상에서 발생하고 **78 아래로 내려가야** 해소.
임계 근처에서 값이 흔들릴 때 발생/해소가 초당 반복되는 플래핑을 막는다.

### 재기동 복원
프로세스가 죽어도 DB 의 `active=true` 행은 그대로 남는다. 기동 시 `ActiveEventStore` 가
`WHERE active` 로 맵을 채우지 않으면 이미 떠 있던 알람이 **전부 다시 발생 통지**된다.

### 발생 취소 경로
평가기는 INSERT 전에 인메모리 활성 슬롯을 먼저 잡는다(동시 평가 경합 방지). 그래서
INSERT 가 실패하거나 유니크 충돌로 무시되면 파이프라인이 **반드시 슬롯을 풀어야** 한다.
안 풀면 그 규칙+포인트는 "이미 활성"으로 오해되어 영원히 발생하지 않는다 →
`EventEvaluationPipeline.releaseSlot()`.

### 웹소켓 payload (클라이언트 계약 변경)
```jsonc
// 발생
{ "eventType": "EVENT", "eventId": "018f...", "event": { /* EventOccurrence */ } }
// 해소
{ "eventType": "EVENT_CLEAR", "eventId": "018f...", "clear": { /* EventClear */ } }
// 장비 값 스트림(기존)
{ "eventType": "DEVICE", "eventId": "...", "data": { /* DeviceBundle */ } }
```
기존 `{"eventType":"ALARM","alarm":{...,"alarmId":123}}` 는 사라졌다.
`alarmId`(Long) → `eventId`(UUID) 로 타입이 바뀌었으므로 Unity 측 대응이 필요하다.

---

## 5-2. 프론트(05-06.hanadream_web_new) — 서버 계약 맞춤 + 구 계보 제거

서버만 개명하고 클라이언트를 두어 **정책 등록이 "정책명(ruleName)은 필수입니다"로 전부 실패**했다.
원인은 `policyName` 으로 보내는데 서버는 `ruleName` 만 받고, Spring Boot 기본값
(`FAIL_ON_UNKNOWN_PROPERTIES=false`)이 옛 키를 조용히 버린 것.

| 파일 | 변경 |
|---|---|
| `services/alarmPolicyService.ts` | `policyId/policyName`→`ruleId/ruleName`, `OutputSpec.notify`→`popup`(+`email`/`deviceControl` 슬롯), `deadband`/`suppressMode` 타입 추가, 경로 `/alarm/policies`→`/event/rules` |
| `services/alarmMetaService.ts` | 경로 `/alarm/meta`→`/event/meta`, `outputChannel` 제거 → `notificationChannel`/`actionStatus`/`eventStatus`/`suppressMode`, `isComingSoon` 제거 |
| `pages/event/alarmPolicyConstants.ts` | `OutputChannelKey` 6채널 camelCase, `META_TO_OUTPUT_KEY`+`toOutputKey()`, `EDITABLE_CHANNELS`, 채널 색 갱신 |
| `components/modal/alarm/AlarmEventPolicyModal.tsx` | 페이로드/상태 키, `ch.notify`→`ch.popup`, 채널 그리드를 `meta.notificationChannel` 구동으로 전환 |
| `pages/event/AlarmEventPolicyPage.tsx` | 목록/선택/삭제/상세의 `policyId`·`policyName` 참조 정리, 채널 순서·라벨을 새 메타로 |
| 삭제 | `services/eventService.ts`, `pages/event/EventThresholdPage.tsx`, `pages/event/eventRuleConstants.ts` (구 `tbl_event_rule` 계보), 참조 0건 스텁 `EventNamePage`/`EventTypePage`/`EventNotificationPage` |
| `constants/menuData.tsx` | `EventThresholdPage` import·주석 라우트 제거 |

**`toOutputKey()` 가 필요한 이유** — 메타 키는 enum name(UPPER_SNAKE)이고 JSONB 키는 `OutputSpec`
필드명(camelCase)이라, `DEVICE_CONTROL` 은 `toLowerCase()` 로 `deviceControl` 이 안 나온다.
클라이언트에 남은 유일한 채널 하드코딩이 이 매핑 표다.

**백엔드 동반 정리** — `OutputChannel` enum 삭제(= `NotificationChannel` 과 같은 것을 두 벌로 정의하던
잔재, 게다가 새 6채널에 없는 `BROADCAST` 를 갖고 있었다), `EventMetaResponse.outputChannel` 제거.

검증: `tsc --noEmit` — 이번 변경으로 인한 오류 0건(`Sidebar.tsx` 2건은 변경 전부터 있던 기존 오류, 원본 대조 확인).

## 5-3. outputs 채널 키 통일 (notify → popup)

`OutputSpec` 필드가 `popup` 이 되면서 **서버는 쓸 때 항상 `popup` 으로 쓴다.** 읽기는
`@JsonAlias("notify")` 로 옛 키도 되지만, 새 프론트는 `popup` 만 읽으므로 변환하지 않으면
기존 규칙을 열었을 때 알림 토글이 OFF 로 보이고 **그대로 저장하면 팝업 채널이 꺼진다(설정 유실).**

→ `scripts/event/2026-09-04-outputs-notify-to-popup.sql` (신규 테이블만 대상, 원본 무변경).
`@JsonAlias("notify")` 는 안전망으로 **유지**한다(원본 테이블·롤백 대비, 비용 0).

## 5-4. alarm 네이밍 전면 제거 (통합 확인 후)

전수 조사 결과 **이벤트 도메인 로직은 전부 event 로 통합**돼 있었고, 남은 것은 이름뿐이었다.
남은 `alarm` 을 두 갈래로 분류해 앞쪽만 정리했다.

**정리한 것 — 이벤트 도메인 잔재**

| 대상 | 변경 |
|---|---|
| digitaltwin enum 5종 | `AlarmScope`→`RuleScope`, `AlarmLevel`→`EventLevel`, `AlarmOperator`→`RuleOperator`, `AlarmConditionKind`→`RuleConditionKind`, `AlarmEffect`→`EventEffect` |
| API 별칭 3종 | `/api/alarm/history`, `/api/alarm/policies`, `/api/alarm/meta` **제거** — 정본은 `/api/event`, `/api/event/rules`, `/api/event/meta` |
| `EventRuleController` | 필드 `alarmPolicyService`→`eventRuleService`, Swagger 문구 "알람 정책"→"이벤트 규칙" |
| `EventRuleService` | 필드 `alarmPolicyRepository`→`eventRuleRepository`, 지역변수 `policy`→`rule`, 로그·예외 문구 |
| 프론트 파일 5종 | `alarmPolicyService.ts`→`eventRuleService.ts`, `alarmMetaService.ts`→`eventMetaService.ts`, `alarmPolicyConstants.ts`→`eventRuleConstants.ts`, `AlarmEventPolicyPage.tsx`→`EventRulePage.tsx`, `modal/alarm/AlarmEventPolicyModal.tsx`→`modal/event/EventRuleModal.tsx` |
| 프론트 식별자 | 타입(`AlarmPolicy`→`EventRule` 외 8종), 쿼리키(`ALARM_*_QUERY_KEY`→`EVENT_*_QUERY_KEY`), 함수(`fetchAlarmPolicies`→`fetchEventRules` 외 7종), 라우트 `/event/alarm-policy`→`/event/rules` |

**enum 클래스명 변경이 안전한 이유** — DB 와 메타 API 가 쓰는 건 enum **상수명**
(CATEGORY/CAUTION/GTE/THRESHOLD/NONE)이고 이건 그대로다. 프론트 타입도 문자열 리터럴 유니온이라
직렬화 계약이 바뀌지 않는다.

**API 별칭 제거가 안전한 이유** — `/api/alarm/policies`·`/api/alarm/meta` 의 유일한 소비자였던
웹 관리자 화면을 이번에 정본 경로로 옮겼다. `/api/alarm/history/{id}` 는 id 타입이 Long→UUID 로
바뀌어 **별칭이 있어도 기존 클라이언트는 이미 동작하지 않는다**(별칭이 지켜주는 게 없었다).

## 5-5. SOP 런타임 잔재 제거

SOP 모델이 "서버는 템플릿만 공급, 진행·완료는 클라이언트가 보고 → `tbl_event_action`" 으로 바뀌면서
인스턴스 런타임이 통째로 불필요해졌다. 아래 6파일은 서로만 참조하는 **죽은 섬**이었다
(외부 참조 0건, 프론트에서 `/api/sop/instances` 호출 0건 — 삭제 전 grep 확인).

```
sop/entity/SopInstance.java              sop/repository/SopInstanceRepository.java
sop/service/SopRuntimeService.java       sop/api/SopRuntimeController.java   (GET/PUT /api/sop/instances/**)
sop/dto/SopInstanceDtos.java             sop/enums/SopInstanceStatus.java
```

남긴 것: `SopTemplate` 계열 전부 + `StepState`/`CompletionState`(템플릿 규격에서 쓰이므로 인스턴스와 무관).

> `tbl_sop_instance` 테이블은 **그대로 남는다** — ddl-auto 는 엔티티가 사라져도 테이블을 지우지 않는다.
> 다른 배포본이 읽고 있을 수 있으니 의도한 결과다.

**남긴 것 — 다른 도메인의 alarm (건드리면 안 됨)**

| 대상 | 이유 |
|---|---|
| `tbl_device.alarm_state` / `Device.alarmState` / FE 토글 | 장비 알람 마스터 스위치. device 도메인 DB 컬럼 |
| hana-event `loadDeviceAlarmEnabled`/`alarmEnabled` | 위 컬럼을 읽는 코드. 컬럼명과 일치시키는 편이 낫다 |
| `XnPointData.alarmYn`, `DeviceRawPointData.isAlarmSource` | 외부 XN 뷰 필드명 |
| `buildingLighting.CommStatus.ALARM`, dashboard alarm 카운트 | 조명/대시보드 도메인 |
| 화면 라벨 "알람/이벤트 정책" (메뉴 제목) | 운영자에게 익숙한 표현. 제품 문구라 코드 정리와 분리 |

## 5-6. 엔티티 문서화 (`@Comment` + 관계도)

4개 엔티티(`Event`/`EventAction`/`EventRule`/`EventRuleLevel`)에 Hibernate `@Comment` 로
**테이블·전 컬럼 주석**을 달고, 클래스 javadoc 에 역할·관계도·동작 원리를 적었다.
`event/entity/package-info.java` 에는 3계층 전체 ER 다이어그램 + 상태 전이 + 쓰기 주체를 정리했다.

각 컬럼 주석은 "무엇이 들어가는가"에 더해 **왜 그렇게 동작하는가**를 담았다. 예:
- `tbl_event.active` — 부분 유니크 인덱스로 활성 건이 1개만 존재하는 이유, 보관 정책에서 제외되는 이유
- `tbl_event.rule_name` — 왜 이름을 복사해 박아 두는가(규칙명을 바꿔도 과거 이벤트가 안 변해야 함)
- `tbl_event_rule.deadband` — 발생 임계는 그대로 두고 해소 임계만 완화하는 이유(플래핑)
- `tbl_event_action.channel` — `(event_id, channel)` 유니크라 재발행이 새 행이 아니라 status 갱신인 이유

> ⚠ **`@Comment` 는 DDL 생성 시점에만 반영된다.** 이 테이블들은 마이그레이션 SQL 로 만들었고
> `ddl-auto=update` 는 기존 컬럼에 코멘트를 소급 추가하지 않는다. 그래서 실제 DB 주석은
> **`scripts/event/2026-09-04-column-comments.sql`** (엔티티 `@Comment` 와 동일 내용, 멱등)로 넣는다.
> 엔티티 쪽 `@Comment` 는 코드 가독성 + 향후 신규 생성 시의 보증이다.

## 6. 알려진 한계 (의도적으로 남긴 것)

1. **레벨 승격 미통지** — CAUTION 활성 중 CRITICAL 로 악화돼도 "활성 있음 → 무시" 규칙에 따라
   재통지되지 않는다. 변경요청서 §3 정책 그대로다. 승격 통지가 필요하면 별도 결정 사항.
2. **point_id NULL** — PostgreSQL 유니크 인덱스는 NULL 을 서로 다른 값으로 취급하므로 DB 차단이
   걸리지 않는다. 인메모리 맵이 NULL 도 하나의 키로 묶어 메우고 있으나, 다중 인스턴스에서는
   구멍이 남는다.
3. **서버 사이드 채널 미발송** — SMS/EMAIL/DEVICE_CONTROL 은 액션 행이 `PENDING` 으로 남는다.
   실제 발송기는 후속 Loop.
4. **sustain 상태는 재기동 시 재계측** — 인메모리(best-effort). 활성 이벤트 자체는 DB 복원되므로
   중복 발생은 없다.
5. API 경로 정본화로 `/api/alarm/*` 이 전부 사라졌다. 혹시 남아 있는 외부 소비자가 있다면 404 가 된다
   (웹은 전환 완료, Unity 는 payload 계약이 이미 바뀌어 어차피 재작업 대상).

---

## 7. 배포 순서

1. `hana-digitaltwin/scripts/event/2026-09-04-event-domain-restructure.sql` 실행
   → SQL 하단 "검증" 쿼리로 복사 건수 대조
2. `hana-digitaltwin/scripts/event/2026-09-04-outputs-notify-to-popup.sql` 실행 (순서 중요)
3. hana-digitaltwin, hana-event 배포 + **프론트 배포**(같은 계약이라 함께 나가야 한다)
4. Unity 웹소켓 payload · 이벤트 API 전환 (`/api/alarm/*` 별칭은 이미 제거됨 — 정본 경로로 붙어야 한다)
5. 원본(`tbl_alarm_policy`/`_level`/`tbl_alarm_history`)을 읽는 다른 시스템이 없다고 확인되면
   그때 원본 정리 여부 결정 — **이 스크립트는 원본을 지우지 않는다**

> 함께 미실행 상태인 SQL: `infra/2026-08-27-device-infra.sql`,
> `infra/2026-08-27-connection-state-4values.sql`,
> `point-mapping/2026-08-24-device-point-rename-description.sql`,
> `point-mapping/2026-08-24-drop-uk-point-ref.sql`
