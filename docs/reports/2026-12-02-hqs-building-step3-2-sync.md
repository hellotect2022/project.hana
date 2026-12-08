# 작업 보고서 — HQS 건물관리 서비스 3-2 동기화

- 일자: 2026-12-02 · 작업: 메인 세션 · 승인: 사용자 "다음단계 진행"
- 설계: `docs/integration/hqs-building/03-design-server.md` §3·§4 · 응답 기준: `06-partner-api-response-spec.md`
- 선행 확인: hqs_building 테이블 22개 · 하이퍼테이블 3개 생성됨(카탈로그 조회)

## 구현

### partner/ — 오토에버 연동
| 파일 | 내용 |
|---|---|
| `PartnerProperties` · `PartnerConfig` | `app.partner.*`. RestClient + **JdkClientHttpRequestFactory**(401 본문 보존), connect 3s / read 30s |
| `PartnerHttp` | 상태+본문 문자열 그대로 반환 (nginx HTML 오류 대응) |
| `PartnerTokenManager` | JWT exp 로 만료 판단, 10분 전 재발급, ReentrantLock 1회 발급, 401 받은 토큰만 무효화 |
| `PartnerApiClient` | 11개 엔드포인트. POST 는 항상 `{}`. 401 → 재발급 후 1회 재시도. `IF000` 아니면 예외. totalCount 불일치 경고 |
| `PartnerErrorCode` | 3000~3005 (NOT_CONFIGURED · UNREACHABLE · AUTH_FAILED · HTTP_ERROR · UNEXPECTED_CODE · BAD_RESPONSE) |
| `dto/PartnerDto` | 원본 필드명 record 13종, ignoreUnknown |

### sync/ — 동기화 잡
| 잡 (sync_log.job_name) | 주기 | 내용 |
|---|---|---|
| MASTER_FLOOR·SEAT·ROOM·LOCKER·FACILITY·PROGRAM | 03:30 + 기동 직후 | 엔드포인트별 트랜잭션, upsert → 소프트 삭제(수신 < 기존×0.5 면 생략). 사물함 그룹은 응답에서 파생, 운영시간은 시설 단위 교체, 프로그램은 삭제 없음 |
| USAGE_SEAT | 5분 | 중복 정리(S2) → 현재 교체 · 스냅샷 · 층별 스냅샷 · 세션 누적 · 현재 시간 버킷 집계 (한 트랜잭션, 슬롯 키로 멱등) |
| USAGE_ROOM_RAW · USAGE_LOCKER_RAW | 5분 | 원문 jsonb 보관 (R1·L1) — 데이터가 있으면 메시지 "구조 확인 필요" |
| RESERVATION | 10분(:02) | 누적 upsert, 삭제 없음 |
| CONGESTION | 1분(:30초) | 지점 upsert + 측정 insert(같은 측정시각 무시) |
| AGGREGATE_DAILY | 00:10 | 전일 좌석 일별 집계(운영시간 08~19시 버킷 + 세션) |
| RETENTION | 04:00 | 스냅샷 90일 · 층별/혼잡도 400일 · 로그 90일 · 원문 14일 |

- `SyncJobRunner`: `SYNC_ENABLED=false`면 스케줄 실행 안 함. 잡별 tryLock(겹치면 SKIP 기록). 예외를 격리하고 sync_log에 FAIL을 남김
- 관리 API (`X-Admin-Key`, `AdminKeyFilter` — 키가 설정되지 않았으면 403): `POST /api/v1/admin/sync/{MASTER|USAGE|RESERVATION|CONGESTION|RETENTION}` · `POST /api/v1/admin/aggregate?date=` · `GET /api/v1/admin/sync-logs`
- SQL 31개 `resources/sql/sync/**`

### 설정 (`application.yml`)
`app.zone` · `app.partner.*` · `app.sync.*`(cron·주기·가드·운영시간·보존) · `app.admin.api-key`. 비밀값은 모두 환경변수 사용, 기본값 없음.

## 검증

| 항목 | 결과 |
|---|---|
| `gradlew test` | **38/38 PASS** (기존 21 + Partner 클라이언트 10 + 중복 정리 4 + 시각 3) |
| Partner 클라이언트 | 실측 샘플 JSON + 실측 오류 형태(401 IF243, 504 HTML)로 MockRestServiceServer 검증: 401 재시도, 토큰 재사용, `{}` 본문, departmentId 앞자리 0 보존, 운영시간 null, 9999 종료일 |
| 중복 정리 | 실측 45건 → 좌석 36석, usageId 9195 → CHECKED_IN |
| SQL 31개 | 실DB(PG 17.9)에서 pg_temp에 테이블을 만들고 PREPARE(파싱 + 파라미터 타입 추론) 후 ROLLBACK → **31/31 OK** |
| 실기동 | **미실시** — mpole DB 비밀번호와 Partner 접속정보 환경변수가 필요함 |

## 추가 변경 — 버전을 하나드림과 맞춤 (사용자 지시, 같은 날)

IntelliJ IDEA CE 2024.3이 Gradle 9.9.3 / Boot 4.2.0 프로젝트를 인식하지 못해서(Gradle 프로젝트로 연결되지 않은 것도 원인), 루트 hana-root와 같은 버전으로 낮췄다.

| 항목 | 변경 전 | 변경 후 |
|---|---|---|
| Gradle wrapper | 9.9.3 | **8.11.1** (루트의 wrapper jar·properties·gradlew 복사) |
| Spring Boot | 4.2.0 | **3.4.1** (dependency-management 1.1.7 그대로) |
| Jackson | 3 (`tools.jackson`) | **2.18.2** (`com.fasterxml`) — `JsonMapper`→`ObjectMapper`, `asString`→`asText`, 검사 예외 처리 |
| 웹 스타터 | starter-webmvc | starter-web |
| springdoc Scalar | 3.2.1 | **2.8.13** (2.8.x = Boot 3.4/3.5 계열, Scalar 모듈 최초 버전) |
| 테스트 스타터 | *-test 4종 | starter-test |
| ErrorController 패키지 | `boot.webmvc.error` | `boot.web.servlet.error` |
| group | com.mpole | com.mpole.hana |

검증: `gradlew clean test` **41/41 PASS** — `ApiDocsEndpointTest` 3개 추가(`/v3/api-docs`에 관리 API·에러 코드 노출, `/scalar` 200, 관리 API 키 없으면 4xx).
IntelliJ에서는 `hana-hqs-building/build.gradle` → **Link Gradle Project**로 연결해야 한다(루트와 별도 빌드).

## 미결·위험

1. **실기동 스모크 필요**: 라우터가 연결된 동안 `MASTER` → `USAGE` → `RESERVATION` → `CONGESTION` 수동 실행 결과와 테이블 건수를 확인해야 한다.
2. 설계서의 운영시간 설정은 `"08:00-19:00"` 문자열이었으나 `business-start-hour: 8` / `business-end-hour: 19` 정수로 구현했다(계산 단순화).
3. 회의실·사물함 이용정보는 아직 구조를 모른다. 원문만 쌓이며, 데이터가 생기면 sync_log 메시지로 알 수 있다.
