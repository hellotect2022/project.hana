# 작업 보고서 — 화장실 부스 재실값 실 DB 기록 (RabbitMQ → tbl_device_current_value)

- **일자**: 2026-09-07
- **담당**: spring-backend-agent (hana-digitaltwin)
- **승인**: 사용자 승인 완료 ("저렇게 한번 만들어봐 줄래? 기존 로직은 주석처리만 해주고 실제로 삭제는 하지 말아줘")
- **상태**: 코드 적용 완료 / 컴파일 PASS / **실기동 스모크 미실시**

---

## 1. 목적

emblaze RabbitMQ `space` 메시지(PIR 누적값)를 받아 화장실 부스 재실 상태를
`tbl_device_current_value.points` 에 실제로 기록한다. 기존 구현은 in-memory mock
(남/여 각 4부스 하드코딩)이라 DB 에 아무것도 남지 않았다.

---

## 2. 설계 결정과 근거

### 2-1. 센서 uuid 매핑을 `ref_device_code` 가 아니라 `property_info` 에 둔다

처음에는 `tbl_device_point.ref_device_code` 재사용을 검토했으나 **중대한 부작용**이 확인되어 철회했다.

| 단계 | 근거 |
|---|---|
| ① gateway 가 `tbl_device_point` 를 **필터 없이 전량** 읽는다 | `DeviceSnapshotStore#loadPointRows` — `SELECT ... FROM tbl_device_point` (WHERE 없음) |
| ② 골격(deviceIndex) 편입 조건은 `device_id != null` **하나뿐** | `rebuildIndexes` — 주석: *"ref 가 없는 포인트는 ... 골격에는 남기고 신호 인덱스에서만 제외"* |
| ③ 기동 시 전량 발행이 **켜져 있다** | gateway `application.yml` — `snapshot.enabled: true`, `publish-all-on-start: true` → `store.markAllDirty()` (`View01SnapshotPollingScheduler:49`) |
| ④ 번들에 **그 장비의 전체 포인트**가 값 없이 실린다 | `drainDirtyBundles` 주석: *"값이 없는 포인트 포함"* |
| ⑤ event 가 **통째로 덮어쓴다** | `CurrentValueService#upsertBulk` — `ON CONFLICT (device_id) DO UPDATE SET points = EXCLUDED.points` |

**결론**: 부스 device 에 포인트 행을 만들면 gateway 기동 시마다 부스 `points` 가 null 로 덮인다.
`ref_device_code` 값 유무와 무관하다(편입 조건이 `device_id` 뿐).

→ 매핑은 `tbl_device.property_info->>'sensor_uuid'` 에 둔다. `property_info` 는 gateway 가 읽지 않는다.
→ **부스 `occ` 는 `tbl_device_point` 에 등록하지 않는다**(A안). 값은 `tbl_device_current_value.points` 에만 존재한다.

`occ` 는 외부 수집 관제점이 아니라 PIR 누적값을 digitaltwin 이 판정한 파생 상태이므로
포인트 매핑 관리 대상이 아닌 것이 의미상으로도 맞다. 소비 코드는 모두 `tagName` 으로 조회하므로
`pointId` 가 null 이어도 영향이 없다.

### 2-2. `save()` 금지, 네이티브 타깃 upsert

`DeviceCurrentValueRepository` 클래스 주석의 경고(*"엔티티 save 금지 — 로드 스냅샷의 points 를
통째로 되써서 1초 값 파이프라인과 경합함"*)를 그대로 지킨다. `connection_state` 는 event 소유라
건드리지 않는다.

### 2-3. 상태 전이 시에만 DB 쓰기

PIR 메시지는 지속적으로 들어온다. `0↔1` 전이가 있을 때만 upsert 하므로 실제 입·퇴실 시점에만
DB 를 친다.

### 2-4. 단일 스레드 직렬화

리스너 경로와 `sweepVacancy()` 가 모두 `boothSaveExecutor`(단일 스레드)를 거친다.
기존 `synchronized(boothLock)` 방식은 lock 안에서 DB I/O 를 하게 되므로 폐기했다.

---

## 3. 변경 내용

### 3-1. 신규

| 파일 | 내용 |
|---|---|
| `integration/emblaze/hqs/BoothMappingCache.java` | `device_uuid → BoothTarget(deviceId, deviceKey)`. `@PostConstruct` 전량 적재, `reload()` 재적재. uuid 중복 매핑 시 warn |
| `integration/emblaze/hqs/BoothCurrentValueWriter.java` | `writeOccupancy(deviceId, deviceKey, "0"\|"1", ts)` → `upsertPoints`. 상수 `TAG_OCC="occ"`, `OCC_OCCUPIED="1"`, `OCC_VACANT="0"` |

### 3-2. 수정

| 파일 | 내용 |
|---|---|
| `device/property/ToiletBoothProperty.java` | `@JsonProperty("sensor_uuid") String sensorUuid` 추가 (+ 선택 근거 주석) |
| `realtime/repository/DeviceCurrentValueRepository.java` | `upsertPoints(deviceId, deviceKey, pointsJson)` 네이티브 upsert 추가. 사용 조건을 javadoc 에 명시 |
| `integration/emblaze/hqs/DeviceWcBoothRepository.java` | `findBoothSensorMappings()` 네이티브 쿼리 추가 (`category_code='BTH'` + `sensor_uuid` 보유) |
| `integration/emblaze/hqs/HqsApiService.java` | mock 상태머신 → 실 DB 경로로 교체. **기존 mock 코드는 삭제하지 않고 전부 주석 보존** |

### 3-3. 수집 흐름

```
RabbitMQ space (device_uuid, pir_accumulation, timestamp)
  → EmblazeMonitoringListeners.onSpace              (기존, 무변경)
  → HqsApiService.saveBoothStatusData               리스너 스레드 즉시 반환
  → boothSaveExecutor (단일 스레드)
      → applyPir
          ① BoothMappingCache.resolve(uuid) → deviceId/deviceKey   (없으면 warn 후 무시)
          ② 첫 샘플이면 기준값만 기록하고 종료
          ③ PIR 증가 → 재실 / 감소 → 비재실 / 동일 → lastMotion 연장
          ④ transitOccupancy: 이전 값과 다를 때만
              → BoothCurrentValueWriter.writeOccupancy
              → tbl_device_current_value.points = [{"tagName":"occ","valueRaw":"1",...}]
  ⑤ sweepVacancy (@Scheduled, 기본 5s)
      재실이면서 now-lastMotion > vacancyTimeoutMs(기본 60s) → 같은 executor 로 "0" 기록
```

### 3-4. 보존된 mock 코드 (주석)

`getBoothStatusData`(mock 조회), `applyPirToMockBooth`, `pickMockBoothIdForDevice`,
`setBoothStatusByBoothId`, `getBoothStatusByBoothId`, `findBoothItem`, `copyFilteredWcList`,
`deepCopyWcItem`, `buildDefaultMockWcList`, `initMockWcStructure`, `boothLock`, `masterWcItems`,
`deviceToBoothId`, `MOCK_SAVE_DELAY_MS`.

`HqsApiController` 는 이미 `getBoothStatusData2` 를 호출하고 있어 호출부 변경 없음.

---

## 4. 동작 변경점

| 항목 | 이전 | 이후 |
|---|---|---|
| 저장 위치 | in-memory mock 리스트 | `tbl_device_current_value.points` |
| 부스 식별 | uuid 해시 → 하드코딩 8부스 | `property_info.sensor_uuid` → 실제 deviceId |
| 저장 지연 | 300ms 시뮬레이션 sleep | 없음 |
| timestamp 파싱 실패 | 이벤트 폐기 | **수신 시각으로 대체**(이벤트 유지) + warn |
| 미등록 uuid | 임의 mock 부스에 매핑 | warn 후 무시 |
| 동시성 | `synchronized(boothLock)` | 단일 스레드 executor 직렬화 |

---

## 5. 검증

```
./gradlew :hana-digitaltwin:compileJava   →  EXIT=0
```

(출력의 `EventRuleService` deprecation 경고는 이번 변경과 무관한 기존 항목)

---

## 6. 운영 전 필수 데이터 작업

**부스 장비의 `property_info` 에 `sensor_uuid` 를 넣지 않으면 아무것도 기록되지 않는다.**
(로그에 `매핑 없는 재실센서 uuid=...` 만 남는다.)

```sql
-- 확인
SELECT d.device_id, d.device_key,
       d.property_info->>'gender'      AS gender,
       d.property_info->>'sensor_uuid' AS sensor_uuid
FROM   core.tbl_device d
JOIN   core.tbl_device_category c ON c.category_id = d.category_id
WHERE  c.category_code = 'BTH'
ORDER  BY d.device_id;

-- 등록 예시 (device_id / uuid 는 실제 값으로)
UPDATE core.tbl_device
SET    property_info = jsonb_set(
           COALESCE(property_info, '{"type":"TOILET_BOOTH"}'::jsonb),
           '{sensor_uuid}', '"<emblaze-device-uuid>"'::jsonb, true)
WHERE  device_id = <부스 device_id>;
```

매핑은 기동 시 1회 적재된다. 등록 후 **재기동하거나 `BoothMappingCache.reload()` 를 호출**해야 반영된다.

---

## 7. 스모크 항목 (미실시)

1. `hdt.integration.emblaze.enabled=true` 로 기동 → 로그 `부스 센서 매핑 N건 로드` 확인
2. space 메시지 2건 이상 수신 → PIR 증가 시 `부스 재실 기록 ... occ=1` 로그
3. `SELECT device_id, points FROM core.tbl_device_current_value WHERE device_id = <부스>;` 로 JSONB 확인
4. `POST /api/hqs/boothStatus` 응답의 `boothStatus` 가 `"1"` 로 바뀌는지
5. 60초 무동작 후 sweep 이 `"0"` 으로 전환하는지
6. PIR 값이 계속 같을 때 **DB write 가 발생하지 않는지**(전이 시에만 쓰기)

---

## 8. 후속 항목 / WARNING

### 8-1. 반드시 지켜야 할 제약 (문서화 필요)

**부스 device 에 `tbl_device_point` 행을 만들면 안 된다.** 만드는 순간 §2-1 의 경로로
gateway 기동 시 `points` 가 null 로 덮인다. 포인트 관리 화면에서 부스 포인트를 등록하지 않도록
운영 가이드에 명시해야 한다. (근본 방어가 필요하면 gateway 골격 제외 로직 변경 요청서 필요 —
`database-agent`/gateway 소유 영역)

### 8-2. 재실 이력 미수집

`tbl_device_value_history` 쓰기 주체는 hana-event 이고 부스는 그 파이프라인을 타지 않는다.
따라서 **재실 이력이 쌓이지 않는다.** HQS 가 화장실 이용 통계(시간대별 사용률, 평균 점유시간)를
요구하면 digitaltwin 이 이력에 직접 쓰는 경로를 추가해야 한다. — 미결정

### 8-3. `getBoothStatusData2` 잔존 결함 (이번 범위 밖, 미수정)

1. `device.getPlacement()` 가 null 이면 NPE (`LEFT JOIN FETCH` 라 발생 가능)
2. `(ToiletBoothProperty)` 캐스팅 — `propertyInfo` 가 null/다른 타입이면 예외
3. `groupingBy` 기본 `HashMap` → `wcList` 순서 비결정. 키가 `UnityLocZone` 엔티티라 equals/hashCode 의존
4. `wcId(zoneName)` — `zone_name` 에 UNIQUE 제약이 없어 중복 가능

### 8-4. 기타

- `BoothMappingCache` 의 `@PostConstruct` 는 emblaze 연동 OFF 상태에서도 기동 시 1회 쿼리한다(경미).
- 매핑 재적재 운영 API 없음 — 부스 추가 시 재기동 필요.
- PIR 기준값·재실 상태는 메모리 보관이라 재기동 시 초기화된다. 다음 센서 메시지에 복구되며,
  그 전까지는 DB 의 마지막 값이 노출된다.
