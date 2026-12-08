# 작업 보고서 — 포인트 원천 소스 플래그(`data_source`)로 gateway 발행 소유권 분리

- **일자**: 2026-09-07
- **담당**: spring-backend-agent (hana-common · hana-digitaltwin · **hana-gateway**)
- **승인**: 사용자 승인 완료 ("1번 오케이 진행해줘 봐")
- **상태**: 코드 적용 완료 / 3개 모듈 컴파일 PASS / **실기동 스모크 미실시**
- **관련**: [부스 재실값](2026-09-07-booth-occupancy-current-value-report.md) · [물리버튼 누적](2026-09-07-wc-button-stats-report.md)

---

## 1. 문제

gateway 뷰 스냅샷 파이프라인이 **자기 것이 아닌 장비까지 발행**한다.

```
loadPointRows()      SELECT ... FROM tbl_device_point     ← WHERE 없음, 전량
rebuildIndexes()     if (deviceId != null) 골격 편입       ← ref 유무와 무관
markAllDirty()       dirtyDeviceIds.addAll(deviceIndex.keySet())
drainDirtyBundles()  번들에 "그 장비의 전체 포인트"(값 없는 것 포함)
hana-event           ON CONFLICT DO UPDATE SET points = EXCLUDED.points   ← 통째 교체
```

결과: RabbitMQ 로 채우는 부스 재실, 계산으로 채우는 누적 카운트를 `tbl_device_point` 에 등록하면
**gateway 기동마다 그 값이 null 로 덮인다.**

`ref_device_code` 유무는 판정에 쓰이지 않는다 — 편입 조건이 `device_id != null` 뿐이다.

---

## 2. 해결 — 명시적 원천 소스 플래그

`ref_device_code` 유무로 **추론**하는 대신 `data_source` 컬럼으로 **명시**한다.
추론은 제어 전용 포인트가 ref 코드를 쓰는 경우(`XnDeviceControlAdapter`)에 바로 틀린다.

### 게이팅 지점 — **두 곳**

| 지점 | 무엇을 막나 |
|---|---|
| `markAllDirty()` | 기동 시 전량 발행에서 비-VIEW01 장비 제외 |
| `rebuildIndexes()` 의 `signalIndex` 편입 | 외부 uuid 를 ref 코드로 쓰더라도 뷰 신호 키 공간에 섞이지 않게 |

`signalIndex` 게이팅이 없으면, 뷰 행의 `deviceCode:pointCode` 와 외부 uuid 가 충돌할 경우
뷰 값이 남의 포인트에 써지고 그 장비가 dirty 가 되어 §5 의 혼합 장비 시나리오가 발동한다.
확률은 낮지만 조건 하나로 막을 수 있어 함께 막는다.

### 하위호환

`data_source IS NULL` = `VIEW01` 취급. **백필 없이 배포해도 기존 동작이 그대로다.**
명시적으로 다른 소스를 찍은 포인트만 제외된다.

---

## 3. 변경 내용

### 3-1. 신규

| 모듈 | 파일 | 내용 |
|---|---|---|
| hana-common | `constant/PointDataSource.java` | `VIEW01/VIEW02/MODBUS/TCP/AMQP/MANUAL/DERIVED/COMMAND` + `fromCode()` + `isView01Fed()` |

### 3-2. 수정

| 모듈 | 파일 | 내용 |
|---|---|---|
| digitaltwin | `device/entity/DevicePoint.java` | `dataSource` 필드 (`@Enumerated(STRING)`, `data_source varchar(32)`) |
| gateway | `.../snapshot/PointSlot.java` | `dataSource` 필드 + 생성자 인자 + `dataSource()` / `isViewFed()` |
| gateway | `.../snapshot/DeviceSnapshot.java` | `hasViewFedPoint()` 추가 |
| gateway | `.../snapshot/DeviceSnapshotStore.java` | `PointRow` 에 필드 추가 · `loadPointRows` SELECT 에 `data_source` · `signalIndex` 게이팅 · `markAllDirty` 게이팅(+제외 건수 로그) |

`apply()`, `drainDirtyBundles()`, `toBundle()`, 값 이월 로직은 **무변경**.

---

## 4. ⚠ 배포 순서 — 반드시 지킬 것

gateway 의 `loadPointRows()` 가 이제 `data_source` 컬럼을 SELECT 한다.
**컬럼이 없는 상태로 gateway 를 띄우면 골격 로드가 실패해 값 파이프라인 전체가 멈춘다.**

```
① 컬럼 생성   (아래 DDL 실행 또는 digitaltwin 선기동)
② gateway 배포
```

digitaltwin 은 `ddl-auto: update` 라 기동 시 컬럼을 자동 생성하지만, 순서를 코드로 강제할 수 없으므로
**DDL 을 먼저 직접 실행하는 편이 안전하다.**

```sql
ALTER TABLE core.tbl_device_point
  ADD COLUMN IF NOT EXISTS data_source varchar(32);

COMMENT ON COLUMN core.tbl_device_point.data_source IS
  '포인트 값의 원천 수집 경로(VIEW01/VIEW02/MODBUS/TCP/AMQP/MANUAL/DERIVED/COMMAND). null 은 VIEW01 취급';
```

### 백필 (선택)

지금은 불필요하다 — 기존 포인트는 전부 뷰 기반이고 `NULL` = `VIEW01` 로 동작한다.
의미를 명시하고 싶으면 현재 동작을 그대로 재현하는 값을 넣는다.

```sql
UPDATE core.tbl_device_point
SET    data_source = CASE
           WHEN ref_device_code IS NOT NULL AND ref_point_code IS NOT NULL THEN 'VIEW01'
           ELSE 'MANUAL'
       END
WHERE  data_source IS NULL;
```

> `MANUAL` 로 찍히는 포인트는 그 장비에 VIEW01 포인트가 하나도 없을 때만 발행에서 빠진다.
> 혼합 장비는 지금과 동일하게 전체 포인트를 발행한다.

---

## 5. 남아 있는 제약 — **혼합 장비 금지**

플래그로 막을 수 <b>없는</b> 경우가 하나 있다.

한 장비에 VIEW01 포인트와 AMQP 포인트가 **섞여 있으면**:

```
뷰 값 하나 변경 → apply() → dirty → drainDirtyBundles → toBundle() 은 slots 전체를 실음
  → AMQP 포인트도 값 없이 실려 나감 → event 가 points 통째 교체 → AMQP 값 null
```

기동 시가 아니라 **평상시 1초마다** 일어나므로 `markAllDirty` 게이팅으로 막히지 않는다.

| 대안 | 판정 |
|---|---|
| `toBundle()` 이 VIEW01 포인트만 싣기 | ✗ 나머지가 배열에서 **삭제**됨 |
| event `upsertBulk` 를 병합으로 변경 | ✗ 1초 30만 행 파이프라인에 부담 |
| **한 장비의 포인트는 한 소스에서만** | **채택 — 운영 규칙** |

부스(AMQP 만)·통계(DERIVED 만)는 이미 이 규칙을 만족한다.

---

## 6. 검증

```
./gradlew :hana-common:compileJava :hana-digitaltwin:compileJava :hana-gateway:compileJava
  →  EXIT=0
```

`@Enumerated(EnumType.STRING)` 을 새로 추가했지만 CHECK 제약은 생기지 않는다 —
오늘 적용한 [`NoEnumCheckPostgreSQLDialect`](2026-09-07-enum-check-constraint-removal-report.md) 덕분에
나중에 소스 종류를 늘려도 제약 위반이 나지 않는다.

### 스모크 항목 (미실시)

1. DDL 실행 후 gateway 기동 → `[Snapshot] 골격 로드 완료` 정상
2. `[Snapshot] 전량 발행 제외 N대` 로그 확인 (현재는 0대가 정상 — 아직 비-VIEW01 포인트가 없음)
3. 기존 장비 값 갱신이 평소대로 동작하는지 (동작 변화 없어야 함)
4. 포인트에 `data_source='AMQP'` 를 찍고 gateway 재기동 → 그 장비가 발행 제외되는지

---

## 7. 이제 가능해진 것 (후속, 미착수)

이 작업으로 **uuid 를 `property_info` 대신 포인트 매핑으로 옮길 수 있다.**

```
② uuid 이전:  property_info.sensor_uuid / button_uuid
              → tbl_device_point.ref_device_code (+ ref_point_code = pir_accumulation / switch_number)
                 data_source = 'AMQP'
③ 통계 포인트: inspect_req_cnt / clean_req_cnt 를 tbl_device_point 에 정식 등록
                 data_source = 'DERIVED'
```

| | `property_info` (현재) | `ref_device_code` (후속) |
|---|---|---|
| 관리 화면 | 없음 — SQL 직접 | 포인트 매핑 화면 + 엑셀 업로드 |
| 센서 추가 시 | 필드를 계속 추가 | 포인트 1개 추가 |
| 조회 메서드 | 신규 작성 | `findByRefDeviceCodeAndRefPointCode` 기존 것 |
| 의미 | 장비 속성 자리에 매핑 정보 | 외부 코드 매핑 = 원래 용도 |

②③ 진행 시 각 포인트의 `data_source` 를 반드시 명시해야 한다(누락 시 `VIEW01` 로 간주되어 덮인다).

---

## 8. 후속 항목 / WARNING

- **`InitDevicePointDataService`(레거시 델타 경로)는 미변경.** 현재 `hdt.dbview.view01.enabled: false` 로
  꺼져 있다. 재활성화한다면 동일한 게이팅이 필요하다.
- **VIEW02 경로 미검토.** 중계기 상태(`InfraStatus`)는 `tbl_device_infra` 를 쓰므로 이 문제와 무관해 보이나
  확인하지 않았다.
- **관리 화면에 `data_source` 선택 UI 없음.** 현재는 SQL 로만 지정 가능.
  프론트 작업은 `react-frontend-agent` 영역이라 별도 요청서 필요.
- **혼합 장비 금지 규칙을 운영 문서에 명시해야 한다** (§5).
