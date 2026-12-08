# HQS 건물관리 서비스 — 2단계 설계 ② 서버

- 작성일: 2026-12-02 · 상태: **설계(승인 대기)**
- DB: [02-design-db.md](02-design-db.md) · API: [04-design-api.md](04-design-api.md)

---

## 1. 프로젝트 기본값

| 항목 | 값 |
|---|---|
| 경로 | `d:\HDD\05-02.hanadream\hana-hqs-building\` — **독립 Gradle 프로젝트**(자체 wrapper·settings). 루트 `settings.gradle`은 변경하지 않음 |
| 생성 | skill `mpole-api-base`(start.spring.io 최신 안정 Boot + BASE 템플릿) |
| 패키지 | `com.mpole.hana.hqsbuilding` |
| Java | 21 (Virtual Thread) |
| 포트 | **8095** (하나드림 사용 포트 8081·8082·8085·8090·8091·8888, 로컬 8080 리슨 중 → 비어 있는 8095) |
| DB | `hdt`의 `hqs_building` 스키마. URL에 `?currentSchema=hqs_building`. DDL은 `db/*.sql` 수동 실행(Flyway 미사용) |
| 문서 | Scalar `/scalar` (내장 JS라 내부망에서 동작) · OpenAPI JSON `/v3/api-docs` |
| 에러 번호 대역 | **3000~3999** (wiki 등록부의 "다음 프로젝트" 대역. 구현할 때 등록부에 기록) |

## 2. 패키지 구조

```
com.mpole.hana.hqsbuilding
├─ global/                      (BASE 템플릿 그대로) config·exception·filter·response·sql
│  └─ config/AdminKeyFilter       /api/v1/admin/** 에 X-Admin-Key 검사 (환경변수 ADMIN_API_KEY)
├─ partner/                     ── 오토에버 Partner API 연동 (외부 경계)
│  ├─ PartnerProperties           base-url · client-id · client-value · 타임아웃
│  ├─ PartnerTokenManager         토큰 캐시 · 만료 10분 전 갱신 · 401 시 1회 재발급
│  ├─ PartnerApiClient            엔드포인트별 메서드 (RestClient + JdkClientHttpRequestFactory)
│  ├─ PartnerErrorCode            3000번대 (3000 연결 실패, 3001 인증 실패, 3002 응답 코드 비정상 …)
│  └─ dto/                        PartnerEnvelope<T>, PartnerPage<T>, FloorItem, SeatItem, SeatUsageItem …
│                                 (원본 필드명 그대로 record, @JsonIgnoreProperties(ignoreUnknown = true))
├─ sync/                        ── 동기화 (쓰기 경로)
│  ├─ SyncProperties              전역 on/off · 잡별 cron · 보존기간 · 운영시간대
│  ├─ SyncJobRunner               공통 실행 틀: 잡별 ReentrantLock.tryLock → sync_log 기록 → 예외 격리
│  ├─ job/MasterSyncJob           층→좌석→회의실→사물함→시설·운영시간→프로그램 (매일 03:30 + 기동 시)
│  ├─ job/UsageSnapshotJob        5분: seats/usage → current 교체 · snapshot · floor_snapshot · session · hourly(현재/직전 시)
│  │                              rooms/usage · lockers/usage → raw_payload 적재 (R1·L1 해소 전)
│  ├─ job/ReservationSyncJob      10분: reservations upsert
│  ├─ job/CongestionSyncJob       1분: congestion → post upsert + measure insert (ON CONFLICT DO NOTHING)
│  ├─ job/DailyAggregateJob       00:10: 전일 usage_daily 확정 (세션 수·평균 사용시간 포함)
│  ├─ job/RetentionJob            04:00: 보존기간 초과 정리
│  └─ repository/                 SyncRepository (batch upsert SQL)
├─ domain/                      ── 조회 API (읽기 경로, 집계·현재 테이블만 읽음)
│  ├─ floor/      controller·service·repository·dto
│  ├─ seat/
│  ├─ room/
│  ├─ locker/
│  ├─ facility/
│  ├─ congestion/
│  ├─ search/
│  ├─ system/     (템플릿) + 동기화 상태 = "서비스 상태"
│  └─ admin/      보완 데이터(층 표시·space_ext·코드) 관리 + 수동 동기화 트리거
└─ support/
   ├─ PeriodResolver              period(TODAY|YESTERDAY|LAST_7D|LAST_30D|CUSTOM) → [from,to) KST
   └─ FloorResolver               floorCode(ALL·11F·PH1 …) → partner floor_id 목록
```

계층 규칙은 BASE 템플릿을 따른다: controller → service → repository(JdbcClient + `resources/sql/{도메인}/{쿼리}.sql`) → dto record.
`sync`와 `domain`은 서로 호출하지 않는다. 테이블만 공유한다.

## 3. Partner 연동 상세

### 3.1 설정 (`application.yml`)

```yaml
app:
  partner:
    base-url: ${PARTNER_BASE_URL:http://100.78.173.16/partner-api}
    client-id: ${PARTNER_CLIENT_ID}          # 기본값 없음 — 문서·코드에 값 금지
    client-value: ${PARTNER_CLIENT_VALUE}
    connect-timeout: 3s
    read-timeout: 30s                        # 전체 좌석·사물함 조회 ~1초, 여유 둠
    token-refresh-before: 10m
```

### 3.2 토큰

- 로그인 응답 `data`(JWT)의 payload를 **서명 검증 없이** base64 디코드해 `exp`를 읽는다(만료 시각을 알기 위한 용도일 뿐).
- 만료 10분 전이거나 토큰이 없으면 `ReentrantLock` 안에서 재발급한다(동시 요청 시 1회만 발급).
- 응답이 401이면 토큰을 무효화하고 재발급한 뒤 **한 번만** 재시도한다.
- 토큰 값은 로그에 남기지 않는다(앞 8자만 기록).
- HTTP 클라이언트는 `JdkClientHttpRequestFactory`를 쓴다. 기본 `HttpURLConnection`이 401 본문을 잃어버린 하나드림의 전례(task-wc-button-kafka)를 반영한 선택이다.

### 3.3 응답 판정

| 조건 | 처리 |
|---|---|
| HTTP 200 + `code == "IF000"` | 성공 |
| HTTP 200 + 다른 code | `PartnerErrorCode.UNEXPECTED_CODE` → sync_log FAIL, 해당 잡만 중단 |
| 401 | 재발급 후 1회 재시도. 또 실패하면 FAIL |
| 타임아웃·IO 오류 | 해당 잡 FAIL. 다음 주기에 자연 재시도(잡 내부 재시도 없음) |
| `items`가 비었거나 `totalCount`와 다름 | 경고만 기록 |

## 4. 동기화 잡 상세

### 4.1 공통 실행 틀 (`SyncJobRunner`)

```
run(jobName, body):
  if !sync.enabled → return              # 개발 PC가 같은 DB에 중복으로 쓰는 것 방지
  if !lock(jobName).tryLock() → sync_log SKIP; return   # 이전 실행이 아직 도는 중
  log = insert sync_log RUNNING
  try   result = body() → update SUCCESS(fetched/upserted/deleted)
  catch e → update FAIL(message 1000자 절삭, http_status) ; 예외는 삼킴(다른 잡에 영향 없음)
  finally unlock
```

> **`app.sync.enabled` 기본값은 `false`**다. 운영 서버 한 대에서만 `true`로 켠다.
> 여러 PC에서 동시에 켜면 Partner 호출과 DB 쓰기가 중복된다(PK·ON CONFLICT 덕분에 데이터가 깨지지는 않지만 호출이 낭비된다).

### 4.2 MasterSyncJob (매일 03:30 · 기동 직후 1회 · 수동 트리거)

순서: floors → seats → rooms → lockers(+groups) → welfare(+operating_hour) → programs.
엔드포인트 하나마다 트랜잭션 하나로 처리한다.

1. 전체 조회(floorId 없이)
2. `INSERT … ON CONFLICT (pk) DO UPDATE` (배치 500건), `synced_at = now()`, `deleted_at = NULL`
3. 소프트 삭제: `UPDATE … SET deleted_at = now() WHERE synced_at < :runStartedAt AND deleted_at IS NULL`
   - **안전장치**: 이번 수신 건수가 직전 노출 건수의 50% 미만이면 삭제 단계를 건너뛰고 경고한다(빈 응답이나 부분 장애 때문에 전부 지워지는 것을 막음).
   - 프로그램은 삭제 단계 없이 upsert만 한다(과거 예약이 참조).
4. 운영시간: 시설 단위로 DELETE 후 INSERT(7행).

### 4.3 UsageSnapshotJob (5분, `0 */5 * * * *`)

```
slot = floor_to_5min(now, KST)
items = partner.seatUsage()                      # 전체
dedup = S2 규칙 적용 (usage_id 중복 → CHECKED_IN 우선, seat 중복 → CHECKED_IN → 큰 usage_id)
TX:
  DELETE tbl_seat_usage_current; INSERT dedup (observed_at = now)
  INSERT tbl_seat_usage_snapshot (slot, …) ON CONFLICT DO NOTHING
  INSERT tbl_usage_floor_snapshot  ← 층별 total(노출 좌석 수)·in_use·reserved (사용이 0건인 층도 행 생성)
  UPSERT tbl_seat_usage_session    ← last_seen_at, checked_in_snapshots + (CHECKED_IN ? 1 : 0), first/last_checked_in_at
  UPSERT tbl_usage_hourly          ← slot이 속한 시간 버킷을 floor_snapshot에서 다시 계산(멱등)
rooms/usage, lockers/usage → tbl_raw_payload (원문 jsonb, 0건이어도 1행 — 구조 파악용)
```

- 슬롯 시각을 키로 쓰므로 같은 슬롯에서 두 번 실행돼도 결과가 같다(멱등).
- 오토에버 장애로 놓친 슬롯은 **채우지 않는다**(과거를 조회할 수 없음). `usage_hourly.sample_count`로 빈 구간을 표시한다.

### 4.4 ReservationSyncJob (10분, `0 2/10 * * * *` — 스냅샷과 2분 어긋나게)

전체 조회 → 프로그램별 reservationList를 펼쳐 upsert. 상태·취소시각·updateDtm을 갱신하고 `last_seen_at`을 기록한다.
응답에서 빠진 예약은 **삭제하지 않는다**(지난 예약이 빠지는 것은 정상이며 이력으로 남겨야 함).

### 4.5 CongestionSyncJob (1분, `30 * * * * *`)

post upsert + measure `INSERT … ON CONFLICT (post_id, measured_at) DO NOTHING`.
측정 시각이 그대로면 중복이 자연스럽게 걸러진다.

### 4.6 DailyAggregateJob (00:10) · RetentionJob (04:00)

- 전일 `tbl_usage_daily`를 확정한다: 운영시간대 평균, 사용률, 세션 수, 평균 사용시간. 당일 값은 조회할 때 hourly와 세션으로 실시간 계산한다.
- 재계산 API(`POST /api/v1/admin/aggregate?date=`)로 특정 일을 다시 계산할 수 있게 한다.
- 보존 정리는 [02-design-db.md](02-design-db.md) §6을 따른다.

### 4.7 설정

```yaml
app:
  zone: Asia/Seoul
  sync:
    enabled: ${SYNC_ENABLED:false}
    master-cron: "0 30 3 * * *"
    master-on-startup: true
    usage-cron: "0 */5 * * * *"
    usage-interval-minutes: 5            # 평균 사용시간 계산 계수 — cron과 반드시 일치
    reservation-cron: "0 2/10 * * * *"
    congestion-cron: "30 * * * * *"
    daily-aggregate-cron: "0 10 0 * * *"
    retention-cron: "0 0 4 * * *"
  stats:
    business-hours: "08:00-19:00"        # 기간 사용률 계산 구간
    business-days: MON-FRI
  retention:
    seat-snapshot-days: 90
    floor-snapshot-months: 13
    congestion-months: 13
    sync-log-days: 90
    raw-payload-days: 14
  admin:
    api-key: ${ADMIN_API_KEY}
  cors:
    allowed-origin-patterns: ${CORS_ORIGINS:}   # Unity WebGL 배포 Origin
```

## 5. 보안·운영

| 항목 | 방식 |
|---|---|
| 조회 API `/api/v1/**` | 무인증 + CORS 허용 Origin 제한 (결정 5) |
| 관리 API `/api/v1/admin/**` | `X-Admin-Key` 헤더 (환경변수). 보완 데이터 수정·수동 동기화를 외부에서 함부로 못 하게 막음 |
| 비밀값 | `DB_PASSWORD` · `PARTNER_CLIENT_ID/VALUE` · `ADMIN_API_KEY` 모두 환경변수 |
| 서비스 상태 | `GET /api/v1/system/status`: 잡별 마지막 성공 시각, 판정(USAGE 15분·MASTER 26시간·CONGESTION 5분 이내면 OK). 화면 상단 "서비스 상태"에 사용 (C7 기본안) |
| 로그 | BASE 템플릿 requestId. 동기화 로그는 `[SYNC:{job}]` 태그 |
| 배포 | `bootJar` → 하나드림과 같은 NSSM 서비스 등록 방식 (`start_server_nssm.bat` 참고). Loop D(서비스 재시작)가 정해지면 그대로 따름 |
| Git | 현재 repo 하위 폴더이므로 하나드림 repo에 함께 커밋할지, 별도 repo로 둘지 **구현 완료 시점에 결정** |

## 6. 테스트

- BASE 공통 테스트 21개 통과 유지
- `PartnerApiClient`: `MockRestServiceServer` + **실측 샘플 JSON**(`samples-2026-12-02/`)으로 역직렬화 테스트
- S2 중복 제거, PeriodResolver(경계: 자정·월말), 5분 슬롯 절삭 단위 테스트
- 집계 SQL은 실DB 스모크로 검증(테스트 컨테이너는 도입하지 않음)
