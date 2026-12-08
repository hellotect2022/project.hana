# 포인트 값 이력 적재 재설계 (계획서, 승인 전)

> **폐기 (2026-10-28)** — 포인트별 테이블 대신 장비 단위 JSONB 로 가기로 결정. 이 문서는 기록용으로만 남긴다.
> 확정 설계: [2026-10-28-value-history-design.md](2026-10-28-value-history-design.md)

- 작성: 2026-10-26
- 상태: **폐기** (위 참고)
- 범위: hana-event(적재), hana-digitaltwin(설정·조회 API), 관리 웹 05-06(설정·조회 화면), DB(core)

## 1. 배경 — 지금 상태

| 항목 | 현재 |
|---|---|
| 적재 | `hana-event` `ValueHistoryService` — 장비 묶음(JSONB)을 `tbl_device_value_history` 에 append. **`.subscribe()` 주석 처리로 꺼져 있음** |
| 테이블 | `tbl_device_value_history(device_id, created_at, device_key, points jsonb)` — 0건인데 216MB(빈 공간), TimescaleDB 하이퍼테이블 아님 |
| 설정 | 카테고리 스키마 `historyMode` (CHANGE 기본 / NONE) — 저장만 되고 **읽는 코드 없음** |
| 조회 | `GET /api/device/{deviceId}/value-history` → 관리 웹 "실시간 값 이력" 화면(`DeviceValueHistoryPage`) |

88 측정(2026-10-26): 값이 있는 포인트 15,699개(장비 10,102대, 장비당 평균 1.55개), 숫자 값 71%. 포인트 정의는 30,600개.

## 2. 코드 조사에서 나온 사실 (설계에 영향)

1. **게이트웨이는 값이 바뀐 장비만 발행한다** (`DeviceSnapshotStore.drainDirtyBundles`). 묶음에는 그 장비의 전체 포인트가 실리고,
   바뀌지 않은 포인트는 이전 `updateDatetime` 을 그대로 갖는다.
2. **`updateDatetime` 은 원천(SI 뷰 `update_datetime`) 시각**이다(`View01ReadService` → `PointSlot.applyIfChanged`).
   원천 시각이 앞으로 갈 때만 값이 갱신된다. → "실제로 새 값을 받았는가" 판정 기준으로 쓸 수 있다.
3. **이벤트 서버 스트림을 거치지 않는 값이 있다** — RabbitMQ(엠블레이즈 조명·부스 재실·버튼)는 digitaltwin 이
   `tbl_device_current_value` 에 직접 병합 기록한다(`EmblazeCurrentValueWriter`, `BoothOccupancyService`).
   → 스트림만 보면 이 값들의 이력이 빠진다.
4. RabbitMQ 경로 값은 포인트 메타가 없으면 `pointId=0` 으로 기록된다 → `point_id` 는 `(device_id, tag_name)` 으로 다시 찾아야 한다.

## 3. 설계

### 3.1 저장 방식 (포인트별 `historyMode`)

| 값 | 화면 표시 | 동작 |
|---|---|---|
| `null` (기본) = PERIODIC | 주기 | 시스템 주기(기본 5분)마다 저장. **원천 시각이 지난 저장 이후 바뀌지 않았으면 저장하지 않음** |
| `CHANGE` | 주기 + 변화 시 | 위 주기 저장 + 값이 바뀐 순간도 저장 |
| `NONE` | 저장 안 함 | 저장하지 않음 |

- 기존 데이터 영향 없음: 지금 저장된 값은 `null`(=기존 CHANGE 기본) 또는 `NONE` 뿐이다. `null` 의 의미가 "주기"로 바뀐다.
- 주기는 포인트별이 아니라 **시스템 전체 하나**(`hdt.history.interval-minutes`, 1·2·5 중 선택, 기본 5).

### 3.2 묵은 값 중복 방지 (방법 1 + 2 조합)

- **방법 1 — 원천 시각(`source_at`) 저장·비교**: 모든 행에 원천 시각을 같이 저장. 주기 저장 때 포인트별 직전 저장 `source_at` 과 같으면 건너뜀.
  → 수집이 멈추면 이력에 **빈 구간**이 생겨 이상을 알 수 있다.
- **방법 2 — 들어오는 스트림 기준**: "변화 시" 행은 이벤트 서버 raw 스트림에서 원천 시각이 앞으로 가고 값이 바뀐 포인트만 기록.
- 주기 저장은 `tbl_device_current_value` 를 읽되(2.3 의 RabbitMQ 값까지 포함하기 위해) 방법 1 로 묵은 값을 거른다.
  스트림만으로 주기 저장을 하면 RabbitMQ 값이 빠지므로 이렇게 나눈다.

| 이력 모습 | 의미 |
|---|---|
| 주기마다 행 있음 | 원천이 계속 새 값을 줌(정상) |
| 행이 비어 있음 | 원천 시각이 멈춤 — 수집 이상 또는 원천이 변화 시에만 시각을 갱신 (§6-3 확인 필요) |
| `kind='C'` 행 | 그 시각에 값이 바뀜 |

### 3.3 테이블 (신규)

```sql
CREATE TABLE core.tbl_point_value_history (
    point_id    bigint            NOT NULL,
    recorded_at timestamptz       NOT NULL,   -- 주기 행: 주기 정각 / 변화 행: 원천 시각
    kind        char(1)           NOT NULL,   -- 'P' 주기, 'C' 변화
    value       double precision  NULL,       -- 숫자 값
    value_text  text              NULL,       -- 숫자가 아닌 값만
    source_at   timestamptz       NULL,       -- 원천 시각(updateDatetime)
    PRIMARY KEY (point_id, recorded_at, kind)
);
SELECT create_hypertable('core.tbl_point_value_history', 'recorded_at', chunk_time_interval => interval '1 day');
ALTER TABLE core.tbl_point_value_history SET (timescaledb.compress, timescaledb.compress_segmentby = 'point_id');
SELECT add_compression_policy('core.tbl_point_value_history', interval '7 days');
SELECT add_retention_policy('core.tbl_point_value_history', interval '<보관기간>');   -- §6-1
```

- 장비 정보는 `point_id → tbl_device_point` 로 찾는다(행에 중복 저장 안 함).
- 예상 용량(현재 15,699포인트, 5분): 하루 약 360MB(압축 전), 압축 후 1년 약 7~13GB(추정, 실측 필요).

### 3.4 적재 (hana-event)

- `PointMetaCache` 에 `historyMode` 와 `(device_id, tag_name) → point_id` 를 함께 캐시(30초 리로드, 기존 방식).
- **`PointHistoryScheduler`** (신규, `EnergySnapshotScheduler` 와 같은 cron 방식): 주기 정각마다
  `tbl_device_current_value` JSONB 를 펼쳐 NONE 이 아닌 포인트 중 `source_at` 이 직전 저장보다 새 것만 INSERT(`kind='P'`).
  직전 저장 `source_at` 은 메모리 맵(기동 시 최근 행으로 채움).
- **`PointChangeHistoryService`** (신규, 기존 `ValueHistoryService` 대체): raw 스트림을 독립 구독, CHANGE 포인트 중
  원천 시각이 앞으로 가고 값이 바뀐 것만 1초 단위로 모아 INSERT(`kind='C'`). 기동 직후 첫 값은 비교 기준만 잡고 저장하지 않음
  (주기 행이 기준을 채움).
- RabbitMQ 경로 값의 "변화 시" 행: 1차 범위에서 제외(주기 행으로만 남음). 필요하면 2차에 digitaltwin 기록부에 추가.

### 3.5 조회 API (hana-digitaltwin) — 기존 API 교체

`GET /api/device/{deviceId}/value-history?from&to&tagName(선택, 복수)&page&size`

```json
{ "content": [ { "recordedAt": "...", "kind": "P", "pointId": 1, "tagName": "st",
                 "pointDisplayName": "상태", "value": 1, "valueText": null, "sourceAt": "..." } ],
  "page": { ... } }
```

- 응답이 "장비 묶음 1건" → "포인트 값 1건" 으로 바뀐다(호환 깨짐). 사용처는 관리 웹 `DeviceValueHistoryPage` 1곳뿐(05-06 검색).
- (선택) 차트용 `GET /api/point/{pointId}/value-history/series?from&to&bucket=5m` — `time_bucket` 집계. 2차로 미룰 수 있음.

### 3.6 관리 웹 (05-06)

- `CategoryManageForm` 이력 저장 선택지: 주기(기본) / 주기 + 변화 시 / 저장 안 함.
- `DeviceValueHistoryPage`: 포인트 행 표(시각·구분·태그·값·원천 시각) + 태그 필터.

## 4. 정리 대상

- `ValueHistoryService`(꺼진 JSONB 적재) 삭제.
- `DeviceValueHistory` 엔티티·ID·리포지토리·DTO 를 새 테이블용으로 교체.
- `tbl_device_value_history` DROP(0건, 216MB) — **§6-2 승인 시**.

## 5. 작업 순서

1. DB 스크립트 `scripts/history/2026-10-26-point-value-history.sql` (멱등) → 88 적용
2. hana-event 적재 2종 + 캐시 확장 + 테스트
3. digitaltwin 설정 정규화(`historyMode`) + 조회 API 교체 + 테스트
4. 관리 웹 설정·조회 화면 + `tsc`
5. 88 반영 후 1시간 적재량·압축률 실측 보고

## 6. 결정 필요

1. **보관 기간** — 예: 1년 / 3년 / 무기한
2. **`tbl_device_value_history` 삭제** 여부 (0건, 216MB)
3. **SI 뷰 `update_datetime` 동작** — 값이 안 바뀌어도 주기적으로 갱신되는가?
   - 갱신된다 → 위 설계 그대로(빈 구간 = 수집 이상).
   - 변화 시에만 갱신 → 값이 일정한 포인트도 빈 구간이 생긴다. 이 경우 "원천 시각이 멈췄어도 장비 통신 상태(`connection_state`)가
     정상이면 주기 행을 저장" 규칙을 추가한다.
4. 차트용 집계 API(§3.5 선택)를 이번에 같이 할지
