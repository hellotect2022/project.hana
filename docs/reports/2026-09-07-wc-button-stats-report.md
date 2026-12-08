# 작업 보고서 — 화장실 물리버튼 누적 카운트 (A안: device + DERIVED 직접 write)

- **일자**: 2026-09-07
- **담당**: spring-backend-agent (hana-digitaltwin)
- **승인**: 사용자 승인 완료 ("A안으로 해주라" — 표의 A = *device + DERIVED 직접 write, 부스 occ 방식 그대로*)
- **상태**: 코드 적용 완료 / 컴파일 PASS / **실기동 스모크 미실시**
- **선행 작업**: [부스 재실값 실 DB 기록](2026-09-07-booth-occupancy-current-value-report.md)

> **정정 이력**: 최초 구현에서 담당자가 승인 범위를 벗어나 로그 테이블(`tbl_wc_button_log`) +
> COUNT 조회 API 구조를 만들었다. 승인된 A안이 아니므로 해당 파일 4개를 제거하고
> DERIVED 포인트 직접 기록 방식으로 재작성했다.

---

## 1. 목적

관제 화면 "화장실조명 운용 현황" 카드의 **점검요청 / 청소요청** 누적 숫자를 만든다.

- 점검요청 = 물리버튼 `switch_number = 0` 눌릴 때마다 +1
- 청소요청 = 물리버튼 `switch_number = 1` 눌릴 때마다 +1

---

## 2. 구조 — 부스 `occ` 와 동일 방식

```
RabbitMQ enocean (device_uuid, switch_number, timestamp)
  → EnOceanIndexDeduplicator 중복 제거 (기존)
  → WcButtonService.handleButtonPress
      ① switch_number → WcButtonType            (미정의면 warn 후 종료)
      ② BoothMappingCache.resolve(uuid) → 부스   (없으면 warn 후 종료)
      ③ HQS wcButton 전송 (실제 부스 정보)
      ④ 통계 장비의 누적 카운트 +1
         → tbl_device_current_value.points [{tagName:"clean_req_cnt", valueRaw:"48"}]
```

누적 카운트는 **통계 장비 1대**의 포인트로 관리한다.

| 태그 | 의미 |
|---|---|
| `inspect_req_cnt` | 점검요청 누적 (버튼 0) |
| `clean_req_cnt` | 청소요청 누적 (버튼 1) |

증가는 **읽기 → +1 → 쓰기**다. 쓰기는 `upsertPointByTag`(태그 단위 병합)를 쓰므로
두 카운트가 서로를 지우지 않는다.

---

## 3. 변경 내용

### 3-1. 신규

| 파일 | 내용 |
|---|---|
| `integration/emblaze/hqs/WcButtonType.java` | `INSPECT("0","점검요청")` · `CLEAN("1","청소요청")`. `fromSwitchNumber()` 는 미정의 값에 null 반환 |
| `integration/emblaze/hqs/WcButtonService.java` | 버튼 처리 — 매핑 조회 · HQS 전송 · 누적 카운트 |

### 3-2. 수정

| 파일 | 내용 |
|---|---|
| `device/property/ToiletBoothProperty.java` | `button_uuid` 추가 — **재실센서와 별개 장비라 uuid 가 다름** |
| `integration/emblaze/hqs/DeviceWcBoothRepository.java` | 매핑 쿼리에 `button_uuid`·`zone_name`·`floor_name` 추가, `findFirstByDeviceKey` |
| `integration/emblaze/hqs/BoothMappingCache.java` | `sensor_uuid`·`button_uuid` **양쪽을 같은 맵에 색인**. `BoothTarget` 에 zoneName/floorName 추가 |
| `integration/emblaze/config/HqsProperties.java` | `buildingId`, `statsDeviceKey` |
| `integration/emblaze/amqp/EmblazeMonitoringListeners.java` | `onEnocean` 이 `WcButtonService.handleButtonPress` 호출. **하드코딩 전송은 주석 보존** |

### 3-3. HQS 전송 페이로드 — 하드코딩 제거

| 필드 | 이전 | 이후 |
|---|---|---|
| `bldgId` | `"aaaaa"` | `hdt.integration.hqs.building-id` |
| `florId` | `"bbbbbb"` | 부스 zone 의 `floor_name` |
| `wcId` | `"ccccc"` | 부스 zone 의 `zone_name` |
| `wcBoothId` | `9` | 실제 `device_id` |

`wcId`/`wcBoothId` 기준은 `getBoothStatusData2` 응답과 동일하게 맞췄다(zone 이름 / deviceId).

---

## 4. 동시성

카운트 증가가 읽기-수정-쓰기라 동시 누름에서 유실될 수 있다.
`WcButtonService` 내부 `counterLock` 으로 직렬화했다 — 누름 빈도가 낮아 단순 lock 으로 충분하다.

---

## 5. 검증

```
./gradlew :hana-digitaltwin:compileJava   →  EXIT=0
```

---

## 6. 운영 전 설정

### 6-1. 필수 — 버튼 uuid 등록

```sql
UPDATE core.tbl_device
SET    property_info = jsonb_set(
           COALESCE(property_info, '{"type":"TOILET_BOOTH"}'::jsonb),
           '{button_uuid}', '"<enocean-button-uuid>"'::jsonb, true)
WHERE  device_id = <부스 device_id>;
```

미등록 시 `매핑 없는 물리버튼 uuid=...` 경고만 남는다. 등록 후 재기동(또는 `BoothMappingCache.reload()`) 필요.

### 6-2. 필수 — 통계 장비 + 건물 식별자 (`application.yml`, 승인 게이트)

```yaml
hdt:
  integration:
    hqs:
      building-id: "<HQS 건물 ID>"
      stats-device-key: "<통계 장비 device_key>"
```

통계 장비를 먼저 등록해야 한다. `stats-device-key` 가 비어 있거나 장비가 없으면
카운트를 건너뛴다(HQS 전송은 계속된다).

---

## 7. WARNING — 카운트의 정본이 하나뿐이다

`tbl_device_current_value.points` 가 유일한 저장소다. 다음 경우 **복구할 원본이 없다.**

1. **gateway 골격 편입 시 기동마다 null 로 덮임**
   통계 장비에 `tbl_device_point` 행을 만들면 발생한다(선행 보고서 §2-1).
   → **통계 장비에는 포인트 행을 만들지 않아야 한다.**
   → `data_source` 플래그 작업(§8-1)이 들어가면 이 위험이 없어진다.
2. **값이 숫자가 아니게 되면** 0 부터 재시작한다(경고 로그 남김).
3. **기간별 집계·부스별 분해·정정이 불가능하다** — 카운터는 원본을 남기지 않는다.
   나중에 "오늘 몇 건", "어느 부스가 많이 눌렸나" 가 필요해지면 원천 이력이 별도로 필요하다.

---

## 8. 후속 항목 / 미결정

### 8-1. `data_source` 플래그 (gateway) — 합의됨, 미착수

`tbl_device_point.data_source` 컬럼 + `DeviceSnapshotStore.markAllDirty()` 게이팅.
`NULL` = `VIEW01` 취급으로 하위호환. 값 목록: `VIEW01/VIEW02/MODBUS/TCP/AMQP/MANUAL/DERIVED/COMMAND`.
**gateway 영역이라 별도 변경 요청서 필요.** §7-1 위험을 없애는 작업이다.

### 8-2. 화면 나머지 두 항목 — 이번 범위 밖

| 항목 | 출처 |
|---|---|
| Total (전체/정상/이상) | 조명 device 집계 — `LightingZoneStatusResponse.aggregate()` 패턴 |
| 알람 | `tbl_event` COUNT — 이미 쌓이는 중 |

### 8-3. 미결정

- **누적 리셋** — 현재 리셋 수단이 없다. 필요하면 관리 API 또는 값 직접 수정
- **HQS 전송 실패 시 재전송** — 현재는 로그만 남기고 버린다
- **통계 장비 카테고리·device_key 명명** — 미정
- **`zone_name` UNIQUE 없음** — `wcId` 로 쓰는데 중복 가능 (선행 보고서 §8-3 과 동일 이슈)
