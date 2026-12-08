# HQS Partner API 응답 구조 기록 (실측)

- 실측 일시: 2026-12-02 13:35 ~ (임시 라우터 연결 `http://100.78.173.16/partner-api`)
- **base URL은 바뀐다.** 정식 URL이 정해지면 서버 설정 `PARTNER_BASE_URL`만 바꾼다. 아래 경로는 base 뒤에 붙는 부분이다.
- 원본 응답: `samples-2026-12-02/` (전체 1회분) · `samples-capture-2026-12-02/` (3분 주기 연속 수집, `_collect.log`에 회차별 건수)
- 이 문서는 라우터를 제거한 뒤 오프라인 개발과 테스트의 **기준 명세**로 쓴다. 공식 명세를 받으면 대조해서 고친다.

---

## 0. 공통

### 0.1 성공 응답 봉투

```json
{ "code": "IF000", "message": "정상 처리 되었습니다.", "timestamp": "2026-12-02T13:35:37.794614258+09:00",
  "data": { "items": [ … ], "totalCount": 45 } }
```

- `data.items`와 `data.totalCount`는 모든 조회 API에서 같다. 페이징은 없다(전체 좌석 2,965건도 한 번에 온다).
- 로그인만 `data`가 문자열(JWT)이다.
- 날짜와 시각은 ISO-8601 `+09:00` 형식이고, 소수점 이하 자릿수가 일정하지 않다(3~9자리). → `OffsetDateTime` 파싱
- 운영시간 필드만 `HH:mm:ss` 문자열이다(`LocalTime`).

### 0.2 오류 응답 (실측)

| 상황 | HTTP | 본문 |
|---|---|---|
| 토큰 없음 | 401 | `{"code":"IF220","data":null,"message":"인증 정보가 존재하지 않습니다.","timestamp":…}` |
| 토큰 오류·만료 | 401 | `{"code":"IF243","data":null,"message":"인증정보가 올바르지 않거나 만료되었습니다. 다시 로그인해주세요.",…}` |
| 메서드 틀림 (floors를 POST로, seats를 GET으로) | 405 | `{"code":"error.web.method-not-allowed","fields":[],"message":"POST: 허용되지 않은 Http method 입니다.",…}` |
| 없는 경로 | 404 | `{"code":"error.web.not-found","fields":[],"message":"존재하지 않는 요청입니다.",…}` |
| **POST인데 본문 없음** | 400 | `{"code":"error.web.bad-request","fields":[],"message":"요청이 올바르지 않습니다.",…}` → **반드시 `{}`를 보낸다** |
| floorId 타입 오류(`"abc"`) | 400 | 위와 같음 |
| 없는 floorId(9999) | 200 | `items: [], totalCount: 0` (오류가 아님) |
| **로그인 비밀값 틀림** | **504** | **nginx HTML 오류 페이지** (JSON 아님, 응답이 늦음) → 클라이언트는 JSON이 아닌 본문도 처리해야 함 |

- 오류 봉투의 형태가 두 가지다. 인증 오류는 `IFxxx` + `data:null`이고, 웹 오류는 `error.web.*` + `fields[]`다.
- 알 수 없는 요청 필드(`startDate` 등)는 무시된다(오류도 안 나고 결과도 그대로). 날짜 필터는 지원되지 않는다.

### 0.3 인증

| 항목 | 값 |
|---|---|
| 로그인 | `POST /api/v1/login/external` body `{"clientId":"…","clientValue":"…"}` |
| 토큰 | `data` = JWT(HS256). claims: `sub`=clientId, `iss`=`hanafnhub`, `aud`=[`hq-office`], `iat`, `exp` |
| 유효기간 | 86,400초(24시간) |
| 사용 | `Authorization: Bearer {token}` |

### 0.4 공통 요청

조회 API(floors 제외)는 모두 `POST` + JSON body `{ "floorId": <number, 선택> }` 이다. floorId를 빼면 전체를 조회한다.

---

## 1. 층 정보 — `GET /inbound/device/api/v1/hqs/floors`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| floorId | number | N | 14~35 (22건) |
| floorName | string | N | `15F`…`1F`, `B1`…`B7` (지하는 F 없음) |
| srtSeq | number | N | 1(15F) … 23(B7) — 2는 비어 있음 |
| useYn | boolean | N | 모두 true |
| updDtm | datetime | N | |

floorId ↔ 층 (srtSeq 순): 15F=16, 14F=15, 13F=14, 12F=17, 11F=18, 10F=19, 9F=20, 8F=21, 7F=22, 6F=23, 5F=24, 4F=25, 3F=26, 2F=27, 1F=28, B1=29, B2=30, B3=31, B4=32, B5=33, B6=34, B7=35

## 2.1 좌석 정보 — `POST …/hqs/seats`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| seatId | number | N | 2,965건, 고유 |
| seatName | string | N | `11N-001` 형식(층+구역문자+번호). 이름 중복 있음(2,647종). `test`, `A020F` 등 예외 존재 |
| seatTypeCode | string | N | BENCH 1169 · NOL 627 · PIN 536 · TEAM 497 · FOCUS 126 · CONR 5 · DUAL 5 |
| floorId | number | N | 층 목록에 없는 값 1·20·27·28·30·32도 소수 있음 |
| isView | boolean | N | false 4건 |
| updDtm | datetime | N | |

## 2.2 좌석 이용정보 — `POST …/hqs/seats/usage`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| usageId | number | N | **같은 usageId가 2행으로 올 수 있음**(9/45) |
| seatId | number | N | |
| seatName | string | N | |
| floorId | number | N | |
| seatUsage | string | N | CHECKED_IN · NOT_CHECKED_IN |
| departmentId | string | N | 앞자리 0이 있는 문자열(`000051265`) — **숫자로 바꾸면 안 됨** |
| departmentName | string | N | |

시각 필드가 없다. 13:35에 45건이 조회됐다.

## 3.1 회의실 정보 — `POST …/hqs/rooms`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| roomId | number | N | 201건 |
| roomName | string | N | `6C-06` 형식 |
| roomTypeCode | string | N | NORML 145 · EXECU 34 · ETC 21 · SPECL 1 |
| roomCapacity | number | N | 0이 있음 |
| floorId | number | N | |
| isView | boolean | N | 모두 true |
| updDtm | datetime | N | |

## 3.2 회의실 이용정보 — `POST …/hqs/rooms/usage`

**구조 미확인.** 13:35과 13:5x에 전체·층별(13개 층)로 조회해도 모두 `items: [], totalCount: 0`이었다.
13:56~16:05 연속 수집 **43회 모두 0건** (근무시간 중임에도) → 데이터가 아직 연동되지 않은 것으로 보인다. 오토에버에 응답 예시를 요청해야 한다(문의서 3번).

## 4.1 사물함 정보 — `POST …/hqs/lockers`

> Postman 컬렉션에는 URL이 `/partner-api/`로 비어 있다. 이 경로는 추정해서 호출해 확인한 것이다.

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| lockerRowId | number | N | 2,863건, 고유 |
| rowName | string | N | `11C-L4-0009` = {그룹명}-{4자리 번호} |
| lockerGroupId | number | N | 46개 |
| lockerGroupName | string | N | `11C-L4` |
| lockerTypeCode | string | N | PERS 2752 · TEAM 111 |
| floorId | number | N | |
| enabled | boolean | N | 모두 true |
| updDtm | datetime | N | |

## 4.2 사물함 이용정보 — `POST …/hqs/lockers/usage`

**구조 미확인.** 3.2와 같다(전체·층별 모두 0건, 연속 수집 43회 모두 0건).

## 5.1 복지시설 정보 — `POST …/hqs/facility/welfare/info`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| facilityId | number | N | 1, 3, 15, 16, 17, 24 |
| facilityName | string | N | 피트니스센터, 리차지존_주간, 리차지존_야간, 웰니스 케어 (교정테라피), 메디컬존, 웰니스라운지 (마사지체어) |
| floorId | number | N | 모두 29(B1) |
| updateDtm | datetime | N | ⚠ 다른 API의 `updDtm`과 이름이 다름 |
| operatingHourList[] | array(7) | N | |
| ├ weekday | number | N | 1~7 (요일 기준 미확인) |
| ├ operateStatus | boolean | N | |
| ├ startTime | `HH:mm:ss` | **Y** | operateStatus=false이면 null |
| └ endTime | `HH:mm:ss` | **Y** | 〃 |

## 5.2 복지시설 프로그램 정보 — `POST …/hqs/facility/programs/info`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| facilityId / facilityName / floorId | | N | 4개 시설(16·17 메디컬존·마사지체어는 없음) |
| programList[] | array | N | 시설별 53·60·60·4건, 총 177건 |
| ├ programId | number | N | |
| ├ programName | string | N | `[10월 1째주] 줌바 프로그램` 등 |
| ├ programStartDtm | datetime | N | `2026-11-30T00:00:00+09:00` |
| ├ programEndDtm | datetime | N | `9999-12-31T23:59:59+09:00` = 상시 |
| ├ durationMaxPersons | number | N | 1 · 10 · 12 · 14 · 100 |
| └ updateDtm | datetime | N | |

## 5.3 프로그램 이용정보(예약) — `POST …/hqs/facility/reservations/info`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| facilityId / floorId / programId | number | N | 예약이 있는 프로그램만(37~38개) |
| reservationList[] | array | N | |
| ├ reservationId | number | N | |
| ├ reservationStartDtm / reservationEndDtm | datetime | N | 끝이 `:59:00`(예 12:00~12:59) |
| ├ reservationStatusCode | string | N | COMPL 28 · PROGR 26 · CANCL 12 (13:35) / 연속 수집 누적: COMPL 1359 · PROGR 1037 · CANCL 528 · **REQUE 43** (새 값) |
| ├ reservedDtm | datetime | N | |
| ├ canceledDtm | datetime | **Y** | CANCL일 때만 값 |
| ├ departmentId / departmentName | string | N | |
| └ updateDtm | datetime | N | |

13:35 기준 당일과 다음 주(12-09) 예약이 섞여 있다. 조회 기간 규칙은 미확인이다.

## 6.1 CCTV 혼잡도 — `POST …/hqs/cctv/congestion`

| 필드 | 타입 | null | 실측 |
|---|---|---|---|
| congestionPostInfoId | number | N | 1~24 |
| congestionPostName | string | N | `연결통로 남쪽` 등 |
| floorId | number | N | 20·21·28·29·30·31 |
| objectCountSum | number | N | 0~8 |
| shareRateSum | number(소수) | N | 0~16 (`2.5`, `1.3`) |
| congestionStatusName | string | N | `여유` 1054 · **`보통` 2** (연속 수집 중 확인). 전체 단계·기준 미확인 |
| parkYn | boolean | N | |
| measurementDateTime | datetime | N | 분 단위 갱신 |
