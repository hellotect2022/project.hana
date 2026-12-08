# 알람 정책 아키텍처 & 인메모리 구조

> 정책은 **digitaltwin(JPA)** 이 DB에 관리하고, 실시간 평가는 **hana-event** 가 DB를
> **역인덱스로 메모리에 올려** Kafka 스트림을 O(1)로 판정한다. 이 문서는 그 데이터 구조와
> 검출 로직 전체를 정리한다.

- 작성일: 2026-07-07
- 관련 코드: `hana-event/.../alarm/` (Reader·Cache·PolicyIndex·PolicyView·Evaluator·Pipeline),
  `hana-digitaltwin/.../alarm/` (Controller·Service·Entity)

---

## 1. 전체 아키텍처 — 관리 · 평가 2계층

```
┌─ 관리 · digitaltwin (WebMVC / JPA) ─────────────────────────────────────┐
│  AlarmPolicyController ──▶ AlarmPolicyService ──▶ tbl_alarm_policy(+_level) │
│  (/api/alarm/policies)     (CRUD, 레벨 전체교체)     (JPA, ddl-auto)          │
└──────────────────────────────────────────────────────────────────────────┘
                    │  같은 Postgres (hdt / core) 공유 · FK 없는 소프트참조
                    ▼
┌─ 공유 DB · Postgres (hdt/core) ────────────────────────────────────────┐
│  tbl_alarm_policy   tbl_alarm_policy_level   tbl_device   tbl_device_category │
└──────────────────────────────────────────────────────────────────────────┘
                    │  hana-event 가 R2DBC 로 읽어 메모리 인덱스 구축 (30초 주기)
                    ▼
┌─ 평가 · hana-event (WebFlux / Reactor) ────────────────────────────────┐
│  [로딩·느림/30초]                                                          │
│    AlarmPolicyReader(4쿼리) ──▶ AlarmPolicyCache ──▶ PolicyIndex(불변) 스왑  │
│                                                                            │
│  [평가·고빈도/건건]                                                        │
│    Kafka(test2) ──▶ InitKafkaConsumer ──▶ ReactiveEventQueue               │
│      ──▶ AlarmEvaluationPipeline ──▶ AlarmEvaluator (PolicyIndex + stateMap)│
│      ──▶ EventHistoryDto(eventType="ALARM") ──▶ WebSocket (/ws/event)       │
└──────────────────────────────────────────────────────────────────────────┘
```

**핵심 분리**: **정책 로딩(느림·30초)** 과 **스트림 평가(빠름·건건)** 를 분리한다.
포인트마다 DB를 치면 고volume에서 감당 불가 → 정책을 **역인덱스로 메모리에 미리 올려**
두고, 평가는 메모리만 O(1)로 조회한다.

---

## 2. DB 구조

### tbl_alarm_policy — 정책 본문

| 컬럼 | 설명 |
|---|---|
| `policy_id` | PK |
| `policy_name` | 정책명 |
| `scope` | `CATEGORY` \| `DEVICE` |
| `category_id` | soft→category (scope=CATEGORY) |
| `device_id` | soft→device (scope=DEVICE) |
| `tag_name` | 매칭 태그 (예: `TEMP`) |
| `point_type` | AI / DI (방어 비교용) |
| `condition_kind` | `THRESHOLD` \| `TOGGLE` |
| `operator` | GTE / LTE / GT / LT |
| `trigger_value` | TOGGLE 트리거값 |
| `display_type` | SIMPLE / SOP / POPUP_SOP |
| `effect_enabled` | 3D 이펙트 on/off |
| `sustain_sec` | 지속조건(초) |
| `cooldown_sec` | 재발생 억제(초) |
| `active` | `true` 만 로딩 |

### tbl_alarm_policy_level — 레벨 (1:N)

| 컬럼 | 설명 |
|---|---|
| `level_id` | PK |
| `policy_id` | FK→policy |
| `level` | CAUTION / WARNING / CRITICAL |
| `threshold_value` | 임계값 (THRESHOLD) |
| `icon` | 아이콘 파일 |
| `effect` | 이펙트 키 |
| `display_order` | 정렬 |

### 평가기가 추가로 읽는 표

| 표 | 용도 |
|---|---|
| `tbl_device` | `device_id → category_id` |
| `tbl_device_category` | `category_id, category_parent_id, depth` (트리) |

> 소프트참조: `category_id`/`device_id` 는 FK 없이 id만 보관. 정합성은 앱이 책임.

---

## 3. 캐시 로딩 — Reader 4쿼리 → buildIndex → 원자 스왑

`AlarmPolicyReader` 가 4개 쿼리를 `Mono.zip` 으로 병렬 로드 →
`AlarmPolicyCache.buildIndex()` 가 불변 `PolicyIndex` 를 만들어 `volatile` 참조를 **통째 교체**.
`REFRESH_INTERVAL = 30초` 마다 반복.

```
refresh()  // 30초 주기. 실패 시 이전 스냅샷 유지(onErrorResume)
  loadActivePolicies()    // SELECT ... FROM tbl_alarm_policy WHERE active=true  → List<PolicyRow>
  loadLevelsByPolicyId()  // 레벨 JOIN(active 정책만) → Map<policyId, List<LevelRow>>
  loadDeviceCategoryMap() // SELECT device_id, category_id FROM tbl_device → Map<Long,Long>
  loadCategoryTree()      // SELECT category_id, category_parent_id, depth → List<CategoryRow>
     │
     ▼ buildIndex()  → 새 PolicyIndex(불변) 생성
  this.index = newIndex;  // volatile 한 번의 대입 = 원자적 publish
```

> **반영 지연 상한 = 30초.** digitaltwin에서 정책을 수정/비활성화해도 다음 리프레시 전까지는
> 이전 인덱스로 평가된다. 평가 스레드는 항상 "이전 완성본" 또는 "새 완성본"만 보고,
> 반쯤 만들어진 인덱스는 절대 못 본다(불변 스냅샷 교체).

---

## 4. 메모리 데이터 구조 — 역인덱스 3종 + 상태맵

`PolicyIndex`(불변 스냅샷)가 인덱스 3종을 보유하고, `AlarmEvaluator`가 상태맵 1종을 별도 보유한다.

**예시 기준 데이터**
```
카테고리 트리:  공조(id=10, depth1)
                 ├ 냉동기(id=100, depth2=소분류)
                 └ AHU  (id=101, depth2=소분류)
디바이스:       Chiller-01(deviceId=5001, category_id=100)
                 AHU-01   (deviceId=5003, category_id=101)
정책 A "고온경보":   scope=CATEGORY, category_id=10, tag=TEMP, THRESHOLD/GTE,
                     levels 주의≥10 / 경계≥11 / 심각≥12
정책 B "냉동기개별": scope=DEVICE,   device_id=5001,  tag=TEMP, ...
```

### ① categoryIndex — `Map<String, List<PolicyView>>`

- **키** = `"C|{소분류categoryId}|{tagName}"`
- CATEGORY 정책의 `category_id`(대/중/소 무엇이든)를 **하위 소분류(depth=2)로 전개**해
  각 소분류 키에 등록 → 중분류 1건이 하위 장비 전체에 자동 적용.

```
"C|100|TEMP"  →  [ 고온경보(A) ]     // 공조(10) 전개 → 냉동기(100)
"C|101|TEMP"  →  [ 고온경보(A) ]     // 공조(10) 전개 → AHU(101)
```

> `expandToSmallCategories(10)` = DFS로 `{100, 101}`. 정책 category_id가 이미 소분류면
> 자기 자신만. depth 정보가 없으면 원본 id로 폴백(디바이스 category_id와 직접 매칭).

### ② deviceIndex — `Map<String, List<PolicyView>>`

- **키** = `"D|{deviceId}|{tagName}"` (전개 없음, 그대로 등록)

```
"D|5001|TEMP"  →  [ 냉동기개별(B) ]  // device_id=5001 정책
```

### ③ deviceCategoryMap — `Map<Long, Long>`

- **키** = `deviceId`, **값** = 소분류 `categoryId`.
- 포인트의 deviceId로 소분류를 찾아 ① categoryIndex 조회에 사용(카테고리 상속 경로).

```
5001  →  100   // Chiller-01 → 냉동기
5003  →  101   // AHU-01 → AHU
```

### ④ stateMap — `Map<String, EvalState>`  (AlarmEvaluator 내부 · ConcurrentHashMap)

- **키** = `"{policyId}|{deviceId}"`. 발생 **상태**(sustain/cooldown)를 정책×디바이스 단위로 보관.
- 인덱스와 달리 **런타임 상태**라 재기동 시 소실(sustain 재계측·cooldown 초기화, best-effort).

```
"1|5001"  →  EvalState{ firstBreachAtMs=1720332000000, lastFiredAtMs=1720332005000 }
```

- `firstBreachAtMs` : 조건 최초 위반 시각(해제 시 null → sustain 리셋)
- `lastFiredAtMs`   : 마지막 발생 시각(cooldown 계산)

### 리스트의 값 — `PolicyView` (정책+레벨 결합, 불변)

```
PolicyView{
  policyId=1, policyName="고온경보", scope="CATEGORY", tagName="TEMP",
  pointType="AI", conditionKind="THRESHOLD", operator="GTE",
  triggerValue=null, displayType="SIMPLE", sopTemplateId=null,
  effectEnabled=true, sustainSec=0, cooldownSec=0,
  levels=[
    PolicyLevelView{ level="CAUTION",  thresholdValue=10.0, icon="경고.svg", effect="YellowPulse", displayOrder=0 },
    PolicyLevelView{ level="WARNING",  thresholdValue=11.0, icon="주의.svg", effect="OrangePulse", displayOrder=1 },
    PolicyLevelView{ level="CRITICAL", thresholdValue=12.0, icon="위험.svg", effect="RedPulse",    displayOrder=2 }
  ]
}
```

> `PolicyView` 는 digitaltwin enum에 의존하지 않고 String으로 값을 보관
> (모듈 간 계약 `AlarmEvent`와 동일한 방침).

---

## 5. 값이 들어올 때 — 알람 검출 로직

입력 포인트 예: `deviceId=5001, tagName="TEMP", valueRaw="12.5"` (Chiller-01)

1. **우선순위 매칭** — `deviceIndex["D|5001|TEMP"]` 있으면 **그것만**(개별 override).
   없으면 `deviceCategoryMap[5001]=100` → `categoryIndex["C|100|TEMP"]` 상속. *(태그별 독립)*
2. **point_type 방어** — 정책 `pointType` 과 포인트 `objectType` 이 둘 다 있고 다르면 skip.
3. **조건 평가**
   - **THRESHOLD**: `parseDouble("12.5")=12.5` → 모든 레벨을 operator로 비교,
     **만족 레벨 중 최고 심각도** 선택.
     GTE 12.5 → 주의(≥10)✓ 경계(≥11)✓ 심각(≥12)✓ → **CRITICAL** 채택.
   - **TOGGLE**: valueRaw를 on/off 정규화(`1/true/on` vs `0/false/off`) 후
     `triggerValue` 와 일치 시 정책 최고 레벨.
4. **sustain** — `stateMap["1|5001"]`: `firstBreachAtMs` 기록, `sustainSec` 경과해야 발생 자격.
   조건 해제 시 `firstBreachAtMs=null`(리셋).
5. **cooldown** — 마지막 발생(`lastFiredAtMs`)로부터 `cooldownSec` 이내면 억제.
   통과 시 `lastFiredAtMs=now`.
6. **발행** — `AlarmEvent` 생성 → `EventHistoryDto(eventType="ALARM")` →
   WebSocket `/ws/event` 브로드캐스트.

### operator 비교 (THRESHOLD)

| operator | 판정 |
|---|---|
| `GTE` | value ≥ threshold |
| `LTE` | value ≤ threshold |
| `GT`  | value > threshold |
| `LT`  | value < threshold |

### 심각도 랭킹 (동시 만족 시 최고 채택)

| level | severity |
|---|---|
| CRITICAL | 3 |
| WARNING | 2 |
| CAUTION | 1 |

---

## 6. 요약

**DB 정책 → (역인덱스 3종 + PolicyView) 메모리 스냅샷** 으로 30초마다 재구성,
스트림 포인트는 `D|dev|tag` / `C|cat|tag` 키로 O(1) 매칭 후 threshold/toggle 판정,
`{policyId}|{deviceId}` 상태맵으로 sustain·cooldown 관리 → WebSocket 발행.

### 알려진 한계 (추적)
- 반영 지연 상한 = 30초(캐시 리프레시 주기).
- `stateMap` 은 인메모리 → 재기동 시 소실(sustain 재계측·cooldown 초기화).
- 다중 인스턴스 구동 시 인스턴스별 중복 발행 가능(상태 비공유).
- `deviceCategoryMap`/카테고리 트리도 30초 스냅샷 → 디바이스 이동/신규는 반영 지연.
