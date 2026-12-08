# 화장실 물리버튼 → Kafka(view01) → event 서버 설계

> 상태: **구현 완료 · 배포 대기** (2026-10-01). 전환 순서 §6 의 1·2·4 코드 반영 완료, 3(규칙 등록)·5(확인)·§7 SQL 확인은 배포 시.
> 범위: digitaltwin 이 RabbitMQ(emblaze enocean)로 받는 버튼 누름을 Kafka `view01` 토픽으로 발행하고,
> event 서버가 기존 파이프라인(현재값 기록 + 규칙 평가)으로 처리한다. HQS 전송은 그대로 둔다.
> Kafka→RabbitMQ 전면 전환(빅뱅)은 별건이며 이 문서는 그와 무관하게 성립한다.

---

## 0. 결론 먼저

- **가능하다. 코드는 적다.** digitaltwin 에 producer 1개(파일 2~3개), event 는 사건형 처리 분기 1개.
- **문제가 되는 지점은 넷**이고 전부 설계로 해결된다. 코드보다 이걸 먼저 정해야 한다.
  1. 현재값 **이중 쓰기** — digitaltwin 직접 upsert 와 event 의 통짜 REPLACE 가 같은 행을 친다 → 쓰기 주체를 event 하나로.
  2. **사건 vs 상태** — 버튼은 해소가 없어 Active 축에 걸리면 두 번째 누름부터 영영 무시 → `suppress_mode=NONE` 추가.
  3. **유실 가능 지점** — event 소비자의 `onBackpressureLatest()` 는 느려지면 중간 메시지를 버린다. 값은 괜찮고 사건은 아니다.
  4. **전제 미충족** — `EventEvaluationPipeline` 의 `subscribe()` 가 아직 주석이라, 이걸 풀기 전엔 어떤 이벤트도 안 난다.

---

## 1. 지금 흐름

```
RabbitMQ enocean 큐
  └ EmblazeMonitoringListeners.onEnocean
      ├ EnOceanIndexDeduplicator      같은 index = 같은 사건 → 중복 수신 제거
      ├ ① EmblazeStatusRouter.route   switch_number 원본을 tbl_device_current_value.points 에 태그 병합 upsert
      └ ② ButtonPressHandler.handle   부스 신원 해석(캐시) → ButtonPressDispatcher(@Async hqs-out) → HQS wcButton POST
```

- 이벤트 행(`tbl_event`)·액션·웹소켓은 **없다.** 화면은 버튼 누름을 모른다.
- ① 의 쓰기는 `upsertPointByTag`(태그 단위 병합)라 같은 장비의 다른 포인트를 지우지 않는다.
- 부스 신원과 포인트 메타는 `AmqpPointMappingCache` 가 기동 시 읽어 둔다. 누를 때 DB 를 치지 않는다.

## 2. 목표 흐름

```
RabbitMQ enocean 큐
  └ onEnocean
      ├ dedup(index)                                      그대로
      ├ ① 직접 upsert                                     ★ 중단 (쓰기 주체를 event 로 이전)
      ├ ②' ButtonEventPublisher.publish(DeviceBundle)     ★ 신규 — Kafka view01 (key=deviceId)
      └ ② HQS 전송                                        그대로

Kafka view01
  └ event View01KafkaConsumer → ReactiveQueue
      ├ CurrentValueService.upsertBulk   현재값 기록 (기존)
      └ EventEvaluationPipeline          규칙 매칭 → ★ 사건형(NONE) 분기 → tbl_event(active=false) + 액션 + 웹소켓
```

gateway 와 **같은 토픽, 같은 메시지 타입(`DeviceBundle`), 같은 key 규칙(deviceId)** 을 쓴다. event 는 발행자가 누군지 모른다.

## 3. 문제 여지 분석

### 3.1 현재값 이중 쓰기 (반드시 해결)

event 의 `CurrentValueService.upsertBulk` 는 `points` JSONB 를 **통째로 교체**한다(`PointDataSource` javadoc 의 전제). digitaltwin ① 을 그대로 두면 같은 행에 두 주체가 쓰고, 순서에 따라 한쪽이 덮인다.

- **결정**: ① 은 **주석 처리**한다(삭제 금지). `EmblazeStatusRouter.route()` 의 `writePoint` 호출과 `onEnocean` 의 ① 호출부 양쪽에 "2026-10-01 Kafka 발행(ButtonEventPublisher)으로 대체" 를 남긴다. 롤백은 주석을 되돌리는 것.
- **전제**: REPLACE 로 잃지 않으려면 **번들에 그 장비의 모든 포인트가 실려야 한다.** enocean 메시지 한 건에 `switch_number` 와 `index` 가 같이 오므로, `route()` 가 하던 대로 메시지의 매핑된 필드를 전부 돌며 `XnPointData` 로 만들어 `points` 에 담는다. 포인트가 1개든 2개든 메시지가 곧 그 장비의 전체 값이다.
  - 단, 메시지에 실리지 않는 포인트(파생값 등)가 버튼 장비에 등록돼 있으면 그것은 덮인다. → 배포 전 SQL 로 확인(§7 a).
- gateway 의 기동 전량 발행은 `data_source` 가 뷰인 포인트가 있는 장비만 대상이라(`hasViewFedPoint`) 버튼 장비는 건드리지 않는다. 버튼 포인트의 `data_source` 가 `AMQP` 인지도 같이 확인.
- 재실 센서(`space` 큐, `pir_accumulation`)는 같은 uuid 라도 **다른 장비**(`ELEC_SR_OCC_…`)로 매핑되므로 버튼 번들에 섞이지 않는다. 재실의 Kafka 전환은 별건.

### 3.2 사건 vs 상태 (반드시 해결)

`2026-09-29-event-state-rules.md` §7 그대로다. 버튼 값은 `2 → 2 → 2` 로 거짓이 되지 않아

- 첫 누름: 발생 → 활성맵 등록
- 두 번째 누름: "이미 활성" → **무시**. 해소도 영영 없음.

`SuppressMode` 에 `NONE` 을 추가하고 평가기에서 분기한다.

| | WHILE_ACTIVE / UNTIL_ACKED (상태형) | NONE (사건형) |
|---|---|---|
| 활성맵 | `tryOccur` 등록 | 등록하지 않음 |
| sustain | 적용 | 무시 (누름은 지속이 없다) |
| deadband | 적용 | 무시 |
| `tbl_event` | `active=true`, 해소 시 `false` | **`active=false, cleared_at=occurred_at`** 로 바로 기록 |
| 해소 통지 | 있음 | 없음 (발생 통지만) |
| 액션/웹소켓 | 있음 | 있음 (동일) |

`active=false` 로 넣으면 부분 유니크 `uk_event_active WHERE active` 에 걸리지 않아 같은 버튼을 연타해도 행이 각각 남는다. 이력이 "누름 1회 = 행 1개" 가 된다.

구현 지점:
- hana-common `SuppressMode` 에 `NONE("억제 없음(사건형)")` 추가 — **common 수정이 필요하다.** enum 값 하나 추가라 기존 소비자에 영향 없음.
- `RuleView.isStateless()` (`"NONE".equals(suppressMode)`).
- `EventEvaluator.evaluateRule`: NONE 이면 활성맵 조회·sustain·deadband 를 건너뛰고, 조건 성립 시 `EvalOutcome.occurred(ev, stateless=true)`. 조건 불성립이면 아무것도 안 한다(해소 개념 없음).
- `EventWriter.insert`: `active` 를 파라미터로 받는다. stateless 면 `false` + `cleared_at=occurred_at`.
- `EventEvaluationPipeline.emitOccurrence`: stateless 면 `releaseSlot` 을 부르지 않는다(등록한 적 없으므로).
- digitaltwin `EventRuleRequest` 검증·규칙 모달 `suppressMode` 선택지에 NONE 노출. 모달에 `suppressMode` 입력칸이 아직 없다(§5 참고) — 이 작업에서 ⑤ 발동 설정에 추가한다.

### 3.3 유실·중복 (알고 선택)

| 지점 | 값(상태) 에서는 | 사건에서는 | 대응 |
|---|---|---|---|
| `View01KafkaConsumer.onBackpressureLatest()` | 중간값 버려도 다음 값이 옴 | **누름 유실** | 평시 부하(수백 건/초 미만)에선 발동 안 함. 사건 토픽 분리는 후속 과제로 두고 지금은 같은 토픽 유지 |
| Kafka at-least-once 재전달(컨슈머 재기동) | REPLACE 라 멱등 | `active=false` 행이 **중복** 생성 가능 | 발생 빈도 낮음. 필요해지면 `tbl_event` 에 `source_ref`(enocean index) 유니크 추가 |
| producer 전송 실패 | — | 누름 유실 | HQS 와 같은 노선(재전송 큐 없음). trace 에 `kafka=FAIL` 남김 |
| digitaltwin dedup(index) | — | — | Kafka 발행 **앞**에서 그대로 수행. 같은 사건이 두 번 발행되지 않음 |

### 3.4 규칙 매칭이 되려면

평가기 매칭 순서(§`EventEvaluator.matchRules`): `tbl_device.alarm_state` → DEVICE 규칙 → 소분류 CATEGORY 규칙.

- 버튼 장비 376대에 DEVICE 규칙을 걸 수는 없다 → **소분류(물리버튼 TB) CATEGORY 규칙** 1~2개.
- `tag_name = switch_number`, `operator = EQ`, `suppress_mode = NONE`.
- 레벨은 심각도인데 버튼은 "요청 종류"다. 두 가지 중 택일:
  - **A. 규칙 2개** — "점검요청" EQ `0,1` / "청소요청" EQ `2,3`. 각 규칙에 레벨 1개. 이벤트 `rule_name` 으로 종류가 구분된다. **권고.**
  - B. 규칙 1개, 레벨별 매칭값 — CAUTION `0,1`, WARNING `2,3`. 심각도에 종류를 억지로 싣는다.
- `point_type` 방어: 규칙의 `point_type` 을 비우거나 버튼 포인트 `objectType` 과 맞춘다.
- `tbl_device.alarm_state` 가 버튼 장비에서 true 여야 한다(마스터 스위치).

### 3.5 메시지 모양

gateway 가 보내는 것과 동일한 `DeviceBundle`. 모든 값이 캐시(`AmqpPointTarget` + `PointMeta`)에 있어 DB 조회 없음.

```json
{
  "deviceId": 1234,
  "deviceKey": "ELEC_BTN_TB_WC-4F-M01-B01",
  "timestamp": "2026-10-01T09:12:33+09:00",          // 센서 pressedAt
  "points": [{
    "deviceId": 1234, "pointId": 98765,
    "pointkey": "ELEC_BTN_TB_WC-4F-M01-B01_switch_number",
    "deviceCode": "776EF4D2-…",                        // emblaze uuid (ref_device_code)
    "pointCode": "switch_number",                      // ref_point_code
    "objectType": "DI", "pointDisplayName": "…", "unit": "",
    "tagName": "switch_number",
    "valueRaw": "2",                                   // 눌린 스위치 번호 그대로
    "alarmYn": null,
    "updateDatetime": "2026-10-01T09:12:33+09:00"
  }, {
    "deviceId": 1234, "pointId": 98766,
    "pointkey": "ELEC_BTN_TB_WC-4F-M01-B01_index",
    "pointCode": "index", "tagName": "index",
    "valueRaw": "48213",                               // 메시지의 매핑된 필드는 전부 싣는다
    "updateDatetime": "2026-10-01T09:12:33+09:00"
  }]
}
```

- `points` 는 메시지 `status` 의 **매핑된 필드 전부**(`route()` 와 같은 순회). 규칙은 `switch_number` 에만 건다.
- `valueRaw` 는 `switch_number` 문자열 그대로. EQ 매칭이 `"2"` 와 `"2"`, `"2.0"` 을 모두 맞춘다.
- key = `deviceId`(문자열) — gateway 와 동일. 같은 장비는 같은 파티션이라 순서가 보장된다.
- `PointMeta` 가 없으면(미등록 포인트) 발행하지 않고 trace 에 남긴다. 값만 있는 반쪽 번들을 REPLACE 로 넣으면 표시명·단위가 비어 버린다(현재 ① 이 겪던 그 문제).

## 4. digitaltwin 구현

`spring-kafka` 는 이미 의존성에 있다(사용처는 없음). reactor-kafka 를 추가하지 않고 `KafkaTemplate` 을 쓴다 — 리스너는 블로킹 스레드라 리액티브 producer 가 이득이 없다.

```
external/emblaze/config/EmblazeKafkaConfig.java      ProducerFactory + KafkaTemplate<String,Object>
                                                     JsonSerializer (ADD_TYPE_INFO_HEADERS=false — event 는 default.type 으로 역직렬화)
                                                     acks=all, enable.idempotence=true
external/emblaze/button/ButtonEventPublisher.java    status 필드 순회(route() 와 동일) → AmqpPointTarget + PointMeta → XnPointData[] → DeviceBundle
                                                     → kafkaTemplate.send(topic, String.valueOf(deviceId), bundle)
                                                     send() 는 비동기(CompletableFuture). 리스너 스레드를 막지 않는다.
                                                     whenComplete 에서 실패 로그(trace 에 kafka=FAIL/OK — 완료 시점이 flush 뒤일 수 있어 로그 한 줄 별도)
external/emblaze/amqp/EmblazeMonitoringListeners     onEnocean: ① 호출부 주석 처리(대체 사유 명시) + ②' 호출 추가
external/emblaze/amqp/EmblazeStatusRouter            route() 의 writePoint 호출 주석 처리(대체 사유 명시). light/space 큐도 이 메서드를 타므로
                                                     enocean 만 주석하려면 호출부(onEnocean)에서 끊는 쪽이 맞다 — route() 자체는 유지
```

> ①(직접 upsert)은 플래그가 아니라 **주석**으로 끊는다(사용자 지시). light/space 큐는 계속 `route()` 로 쓰므로
> `route()` 메서드는 남기고, `onEnocean` 에서 `recordRoute(trace, emblazeStatusRouter.route(...))` 줄만 주석한다.

yml (digitaltwin):
```yaml
spring:
  kafka:
    bootstrap-servers: 192.168.250.249:9092       # gateway/event 와 동일
hdt:
  kafka:
    topic:
      view01: view01                                # gateway/event 와 동일해야 함
```

`HdtKafkaTopicProperties` 는 gateway/event 에 각각 있다. digitaltwin 에도 같은 모양으로 둔다(공통화는 하지 않는다 — common 에 설정 클래스를 두지 않는 기존 방침).

## 5. event 구현

§3.2 의 사건형 분기가 전부다. 파일: `SuppressMode`(common), `RuleView`, `EvalOutcome`, `EventEvaluator`, `EventWriter`, `EventEvaluationPipeline`.

프론트: 규칙 모달 ⑤ 발동 설정에 `suppressMode` select(WHILE_ACTIVE / UNTIL_ACKED / NONE) 추가. 메타 `suppressMode` 가 이미 내려오므로 select 하나다. deadband 입력은 이 작업 범위가 아니다(보류 중).

## 6. 전환 순서

```
1. [event]       EventEvaluationPipeline.subscribe() 주석 해제        ← 전제. 이게 없으면 아무 이벤트도 없다
2. [common/event/dt/front]  suppress_mode=NONE                         ← 코드 배포
3. [DB]          버튼 소분류 CATEGORY 규칙 등록 (EQ, NONE, 규칙 2개)      ← 화면에서
4. [dt]          producer + ① 주석 처리 배포                             ← 이 순간부터 버튼 현재값은 event 가 쓴다
5. 확인          tbl_event 에 active=false 행, 웹소켓 EVENT, HQS 전송 결과 trace 가 한 누름에 모두 남는지
```

롤백: 4 의 주석을 되돌리고 publisher 호출을 주석한다. 1~3 은 그대로 둬도 무해하다.

결정 사항(2026-10-01 확정): 사건 토픽은 `view01` 공용 · 규칙은 2개(점검/청소) · ① 은 주석 처리 · 번들에는 메시지의 매핑된 필드 전부.

## 7. 배포 전 확인 SQL (hdt/core)

```sql
-- (a) 버튼 장비의 포인트가 enocean 메시지 필드(switch_number, index)만으로 구성되는지.
--     그 밖의 태그(파생값 등)가 있으면 REPLACE 로 덮인다 → §3.1 전제 위반
SELECT d.device_id, d.device_key,
       string_agg(p.tag_name || '/' || coalesce(p.data_source,'(null)'), ', ') AS tags
  FROM core.tbl_device d JOIN core.tbl_device_point p ON p.device_id = d.device_id
 WHERE d.device_key LIKE 'ELEC_BTN_TB_%'
 GROUP BY d.device_id, d.device_key
HAVING bool_or(p.tag_name NOT IN ('switch_number', 'index'))
    OR bool_or(p.data_source IS DISTINCT FROM 'AMQP');
-- → 0행이면 통과

-- (b) 버튼 장비의 alarm_state. false 면 규칙이 매칭되지 않는다
SELECT alarm_state, count(*) FROM core.tbl_device WHERE device_key LIKE 'ELEC_BTN_TB_%' GROUP BY 1;

-- (c) 버튼 소분류 category_id (CATEGORY 규칙 등록용)
SELECT DISTINCT c.category_id, c.category_name
  FROM core.tbl_device d JOIN core.tbl_device_category c ON c.category_id = d.category_id
 WHERE d.device_key LIKE 'ELEC_BTN_TB_%';
```

## 8. 범위 밖 (후속)

- HQS 전송을 event 의 액션 채널로 옮기는 것 — 지금은 digitaltwin 에 그대로 둔다.
- 사건 전용 토픽 분리(`onBackpressureLatest` 유실 회피) — 부하가 실제로 문제 되면.
- `tbl_event.source_ref` 로 at-least-once 중복 차단.
- Kafka → RabbitMQ 전면 전환.
