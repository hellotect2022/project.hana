# HQS 건물관리 서비스 — 2단계 설계 ③ API 명세 · ④ Gap 처리 확정표

- 작성일: 2026-12-02 · 상태: **설계(승인 대기)**
- 소비자: Unity WebGL 클라이언트(별도 담당자). **이 문서는 설계 기준이고, 인계는 Scalar 문서(`/scalar`)로 한다.**

---

## 1. 공통 규약

| 항목 | 규약 |
|---|---|
| Base | `http://{host}:8095/api/v1` |
| 응답 | BASE 템플릿 `ApiResponse` → `{ success, data, message, error, requestId }` |
| 시간 | ISO-8601 `+09:00` (예 `2026-12-02T13:35:00+09:00`) |
| 층 파라미터 | `floor` = `tbl_floor_display.floor_code` (`ALL` 기본, `11F`, `B1F`, `PH1` …) |
| 기간 파라미터 | **`from`·`to` 필수** (`yyyy-MM-dd`, KST, 양끝 포함, 최대 366일). 2026-12-02 `period` 파라미터 폐지 — 화면의 금일·전일·최근 7일·30일 버튼은 Unity가 날짜로 바꿔 보낸다 |
| 공통 응답 필드 | 통계 응답에는 `asOf`(데이터 기준 시각)와 `dataFrom`(수집 시작일 — 그 이전 기간은 비어 있음, C1)을 포함한다 |
| 상태 값 | `IN_USE` · `RESERVED` · `VACANT` · `DISABLED` |
| Scalar 정렬 | 태그·summary 알파벳 순. summary 앞에 `01.02` 같은 번호를 붙여 화면 순서대로 정렬 |
| DTO | 모든 필드에 `@Schema(description, example)` |

## 2. 엔드포인트

### 00. 공통

| # | Method · Path | 설명 | 주요 응답 필드 |
|---|---|---|---|
| 00.01 | `GET /floors` | 화면 층 목록(전층·PH 포함, 표시 순) | `floorCode, displayName, sortOrder, unityFloorKey, counts{seat, room, lockerGroup, facility}` |
| 00.02 | `GET /search?type=&keyword=&floor=&page=&size=` | 통합검색 (type: `SEAT`·`ROOM`·`LOCKER`·`FACILITY`) | `items[{type, id, name, floorCode, floorName, zoneName, usageName, departmentName, status}]` + page |
| 00.03 | `GET /system/status` | 서비스 상태(동기화 건강도) | `overall(OK·DELAYED·DOWN), jobs[{job, lastSuccessAt, status}]` |
| 00.04 | `GET /codes?group=` | 코드표(유형 표시명) | `[{group, code, name}]` |

### 01. 좌석

| # | Method · Path | 화면 영역 | 주요 응답 필드 |
|---|---|---|---|
| 01.01 | `GET /seats?floor=` | 3D 색칠 + 검색 상세 | `[{seatId, seatName, typeCode, typeName, floorCode, zoneName, unityObjectKey, status, departmentName}]` |
| 01.02 | `GET /seats/summary?floor=` | 좌석 운영 현황 | `{total, inUse, reserved, vacant, usageRate, asOf}` |
| 01.03 | `GET /seats/stats?floor=&period=&from=&to=` | 사용 통계(도넛 + 평균 사용시간 + 총 사용 수) + 사용 추이 | `{usageRate, avgUsageMinutes, totalUsageCount, hourly[{hour 0~23, usageRate, inUseAvg, sampleCompleteness}], asOf, dataFrom}` |
| 01.04 | `GET /seats/ranking?floor=&period=&order=TOP\|BOTTOM&limit=5` | 예약 순위 TOP5 | `[{rank, seatId, seatName, usageCount, floorCode, zoneName, usageName}]` |

### 02. 회의실 — R1 해소 전까지 현황·통계는 **구조만 고정, 값은 빈 응답(0)**

| # | Method · Path | 화면 영역 | 주요 응답 필드 |
|---|---|---|---|
| 02.01 | `GET /rooms?floor=` | 3D 색칠 | `[{roomId, roomName, typeCode, typeName, capacity, floorCode, zoneName, usageName, unityObjectKey, status}]` |
| 02.02 | `GET /rooms/summary?floor=` | 운영 현황 | `{total, inUse, reserved, vacant, usageRate, asOf}` ⏳ |
| 02.03 | `GET /rooms/stats?…` | 사용 통계·추이 | 01.03과 같은 형식 ⏳ |
| 02.04 | `GET /rooms/ranking?…` | 예약 순위 | `[{rank, roomId, roomName, reservationCount, capacity, location}]` ⏳ |

### 03. 사물함 — L1·L2 해소 전까지 사용 관련 값은 ⏳

| # | Method · Path | 화면 영역 | 주요 응답 필드 |
|---|---|---|---|
| 03.01 | `GET /lockers/groups?floor=` | 3D 그룹 표시 | `[{groupId, groupName, floorCode, total, inUse, vacant, unityObjectKey}]` |
| 03.02 | `GET /lockers/groups/{groupId}` | 그룹 팝업(번호 격자, 공석) | `{groupId, groupName, vacantCount, gridCols, cells[{lockerId, no, rowName, typeCode, status}]}` |
| 03.03 | `GET /lockers/summary?floor=` | 운영 현황 | `{total, inUse, vacant, usageRate}` ⏳ |
| 03.04 | `GET /lockers/stats?…` | 사용 통계·추이 | 01.03과 같은 형식 ⏳ |
| 03.05 | `GET /lockers/unused?floor=&limit=5` | 미사용 TOP5 | `{unusedTotal, items[{rank, lockerId, rowName, reason, unusedDays}]}` ⏳ |

`no`는 rowName의 마지막 일련번호(`11C-L4-0009` → 9)다. `gridCols`는 `space_ext`에 값이 없으면 기본값 3을 쓴다.

### 04. 복지시설

| # | Method · Path | 화면 영역 | 주요 응답 필드 |
|---|---|---|---|
| 04.01 | `GET /facilities?floor=` | 3D 색칠 + 목록 | `[{facilityId, name, floorCode, unityObjectKey, operating(bool), capacity, currentCount}]` |
| 04.02 | `GET /facilities/{id}` | 시설 팝업 | `{facilityId, name, capacity, currentCount, status(OPEN·CLOSED), todayHours{start,end}, weekHours[7], todayReservations{total, canceled, upcoming}, programs[{programId, name, start, end, maxPersons}]}` |
| 04.03 | `GET /facilities/summary?floor=` | 운영 현황 | `{total, operating, closed, operatingRate}` (W3: 시설 단위로 재정의) |
| 04.04 | `GET /facilities/stats?period=…` | 사용률 파이 + 평균 사용시간 + 총 사용 수 + 추이 | `{shares[{facilityId, name, count, ratio}], avgUsageMinutes, totalUsageCount, hourly[{hour, activeAvg}]}` |
| 04.05 | `GET /facilities/reservation-status?period=…` | 예약현황(예약/취소 막대) | `[{facilityId, name, reserved, canceled}]` |

### 05. 혼잡도 (화면 미정, G1)

| # | Method · Path | 응답 |
|---|---|---|
| 05.01 | `GET /congestion?floor=` | `[{postId, postName, floorCode, objectCount, shareRate, statusName, parkYn, measuredAt, unityObjectKey}]` |
| 05.02 | `GET /congestion/{postId}/history?from=&to=` | `[{measuredAt, objectCount, shareRate, statusName}]` (최대 7일) |

### 99. 관리 (`X-Admin-Key` 필요, Unity에서는 사용하지 않음)

| # | Method · Path | 설명 |
|---|---|---|
| 99.01 | `GET·PUT /admin/floors` | 층 표시 매핑(표시명·순서·PH 연결·Unity 키) |
| 99.02 | `GET /admin/space-ext?type=&floor=` · `PUT /admin/space-ext/{type}/{id}` · `PUT /admin/space-ext/bulk` | 구역·용도·정원·격자·Unity 키·숨김 |
| 99.03 | `GET·PUT /admin/codes` | 코드표 |
| 99.04 | `POST /admin/sync/{job}` | 수동 동기화 (`MASTER`·`USAGE`·`RESERVATION`·`CONGESTION`) |
| 99.05 | `POST /admin/aggregate?date=` | 특정 일 집계 재계산 |
| 99.06 | `GET /admin/sync-logs?job=&size=` | 동기화 로그 조회 |

보완 데이터를 대량 입력할 때는 엑셀 대신 99.02 bulk(JSON)를 쓴다. 관리 화면은 범위 밖이며 필요하면 후속으로 진행한다.

## 3. 화면 → API 대응표 (Unity 담당자 인계용 초안)

| 화면 | 호출 API |
|---|---|
| 좌측 층 메뉴 | 00.01 |
| 상단 검색 | 00.02 |
| 상단 서비스 상태 | 00.03 |
| [좌석] 3D / 운영 현황 / 통계·추이 / 순위 | 01.01 / 01.02 / 01.03 / 01.04 |
| [회의실] 같은 구성 | 02.01 ~ 02.04 |
| [사물함] 3D 그룹 / 그룹 팝업 / 현황 / 통계 / 미사용 | 03.01 / 03.02 / 03.03 / 03.04 / 03.05 |
| [복지시설] 3D / 팝업 / 현황 / 통계 / 예약현황 | 04.01 / 04.02 / 04.03 / 04.04 / 04.05 |

갱신 주기 권장: 현황·3D 상태는 **1분 폴링**(데이터가 5분마다 갱신), 통계는 조회 버튼을 누를 때.

---

## 4. Gap 처리 확정표

처리 방식: **(a)** 우리가 계산 · **(b)** 보완 테이블 수동 입력 · **(c)** 오토에버에 요청 · **(d)** 기획 확인·변경

| # | 항목 | 처리 | 구현 반영 | 해소 전 화면 동작 |
|---|---|---|---|---|
| C1 | 기간 통계 이력 없음 | a + c | 스냅샷·세션·집계 테이블 | `dataFrom` 이전은 빈 값 |
| C2 | PH1·PH2, 전층 | b + a | `floor_display` 시드, ALL 합산 | PH층은 0건 |
| C3 | 층 표시명 | b | `floor_display.display_name` | 시드값(`B7F`) |
| C4 | 3D 오브젝트 매핑 | b (+ Unity 합의) | `unity_object_key` (NULL이면 **이름 그대로**: seatName·roomName·lockerGroupName·facilityId) | 이름 기준 |
| C5 | 구역·용도·동 | b + c | `space_ext.zone/usage/building` | NULL → 화면 "–" |
| C6 | 테스트·고아 데이터 | a + b | 노출 조건(§DB 5), `hidden` | 자동 제외 |
| C7 | 서비스 상태 정의 | a + d | 00.03 | 동기화 건강도 기준 |
| C8 | 코드 의미 | c + b | `tbl_code` | 코드 원문 표시 |
| S1 | "사용" 정의 | d | IN_USE=CHECKED_IN, RESERVED=NOT_CHECKED_IN | 기본안 |
| S2 | usageId 중복 | c + a | dedup 규칙 | CHECKED_IN 우선 |
| S3 | 평균 사용시간 | a + c | 체크인 스냅샷 수 × 5분 | ±5분 근사 |
| S4 | 사용 추이 | a | `usage_hourly` | – |
| S5 | 좌석 순위 규모·위치 | a + d | 순위는 세션 수, 규모는 미제공 | 규모 열 없음 |
| R1 | 회의실 usage 구조 | c | raw_payload 수집 → 구조 확인 후 `db/04-…sql` 추가 | 현황·통계 0 |
| R2 | 회의실 위치 | b | space_ext | "–" |
| R3 | "석" 단위 | d | – | Unity 표기 |
| L1 | 사물함 usage 구조 | c | raw_payload 수집 | 사용 0 |
| L2 | 미사용 TOP5 | c → 없으면 d | – | 빈 목록 |
| L3 | 격자 배치 | b | `space_ext.grid_cols`, 일련번호 순 | 3열 |
| L4 | 사물함 평균 사용시간 | d | – | 숨김 권장 |
| W1 | 시설 정원·현재 인원 | b + a | 정원 = ext.capacity, 현재 = 진행 중인 비취소 예약 수(1건 = 1명 가정) | 정원 NULL → "–" |
| W2 | 예약 조회 기간 | a + c | 10분 누적 upsert | – |
| W3 | 시설 현황 단위 | d | 04.03을 운영 중/종료 시설 수로 정의 | – |
| W4 | 시설 상태 | a | 운영시간 + 현재 시각 | – |
| G1 | 혼잡도 화면 | d | 05.xx 제공 | – |
| G2 | 측정 지점 위치 | b | space_ext CONGESTION_POST | 이름 기준 |
| N1 | **추이 차트의 막대/선 의미** (신규) | d | API는 사용률·평균·최대를 모두 제공 | Unity가 선택 |
| N2 | **기간 사용률 분모 시간대** (신규) | d | 평일 08~19시 (설정값) | 기본안 |
