# [Loop 12] 소방 화재탐지 포인트 연계DB 적재 + server.js 수동 시뮬레이터 — 작업 보고서

- 작성일: 2026-07-27
- 승인 요청서: `qa/change-requests/2026-07-27-loop12-fire-detector-simulator.md` (승인 완료)
- 상태: **완료 (실기동 스모크 테스트 PASS)**

## 1. 결과 요약

소방방재 > 화재탐지 > {화재수신반·중계기·감지기류} 4,128 포인트를 연계DB에 적재하고,
`vwdt02-updater/server.js`에 **디바이스별 수동 화재 시뮬레이터**를 추가했다.
자동반복/전체 일괄 업데이트에서 소방 소분류는 제외됨을 실기동으로 검증했다.

## 2. Part A — 데이터 적재 (05-08.hanadream_db)

- **A-1 (Postgres)** `fill_fire_ref.py`: cat 19/20/21 포인트 4,128건에
  `ref_device_code=device_key`, `ref_point_code=point_key` UPDATE + COMMIT. 매핑 4128/4128 검증.
- **A-2 (MSSQL)** `export_fire_points.py` → `load_fire_vwdt02.js`:
  `vwDigitalTwin_02`에 4,128행 MERGE(INSERT). 테이블 872 → 5,000행.
  - 컬럼: NO(57281~ 순차), SUB_IF_TYPE(소분류명), DEVICE_CODE=device_key, POINT_CODE=point_key,
    POINT_NAME='화재감지', OBJECT_TYPE='DI', VALUE='0', UPDATE_DATETIME=GETDATE(), ALARM_YN='N'.
  - 적재 확인: 감지기류 3,740 / 중계기 380 / 화재수신반 8.
  - 멱등: POINT_CODE UNIQUE + `MERGE ... WHEN NOT MATCHED`. 재실행 시 중복/덮어쓰기 없음.

## 3. Part B — server.js 수정 (vwdt02-updater/server.js)

- 상수 `FIRE_TYPES=['화재수신반','중계기','감지기류']`, `FIRE_IN`(SQL IN 목록) 추가.
- **자동 경로에서 제외** (`SUB_IF_TYPE not in (FIRE_IN)`):
  - `/api/types`(카드 목록), `updateAllBulk`(전체 일괄), `updateType`(방어), `/api/update`(소방 type 거부).
- **신규 엔드포인트**:
  - `GET /api/fire/types` — 소분류별 개수 + 화재중(VALUE='1') 개수.
  - `GET /api/fire/devices?sub&q&limit` — 디바이스 목록(검색/상한 500, 최대 2000) + 전체 개수.
  - `POST /api/fire/set?point&value` — 포인트 VALUE/ALARM_YN/UPDATE_DATETIME 갱신(소방만).
  - `POST /api/fire/reset?sub` — 소분류 전체 VALUE='0', ALARM_YN='N'.
- **신규 UI 섹션** "🔥 소방 화재 시뮬레이션(수동)": 소분류 select + 검색 + 디바이스 테이블
  (화재/정상 토글) + 소분류 전체 정상화. 자동반복 없음.
- 기존 로직(엘리베이터/타입별/전체/genValue) 무변경. run.bat/.env/package.json 무변경.

## 4. 실기동 스모크 테스트 (PASS)

| 항목 | 기대 | 결과 |
|---|---|---|
| `/api/fire/types` | 3소분류 집계 | 감지기류 3740/중계기 380/수신반 8, fired 0 ✓ |
| `/api/types` 소방 제외 | 소방 미포함 | 타입 19종, 소방 없음 ✓ |
| `/api/fire/set value=1` | 1행, Y | updated 1, value 1, alarmYn Y ✓ |
| `/api/update-all` 소방 제외 | 872행만 | updated/total 872/872 (소방 4128 미포함) ✓ |
| 전체 업뎃 후 소방값 보존 | VALUE=1 유지 | 여전히 1 (안 덮어씀) ✓ |
| `/api/fire/reset` | 정상화 | updated 1 → fired 0 ✓ |

## 5. 후속 항목(추적)

- (연계) 이 값이 우리 시스템 화면까지 흐르려면 gateway `DbViewReadService`가 읽는 뷰가
  `vwDigitalTwin_02`여야 함(현재 `_01`). **사용자가 수동으로 전환 예정** → 본 Loop 범위 밖.
- (알람) fire_alarm=1 → 알람정책 평가(hana-event) → 이벤트/알람이력 파이프라인 연동은 별도 검증.
- (성능) `/api/fire/devices` 감지기류 3,740건은 limit 500 상한 + 검색 권장(UI 안내 있음).
- (보안) 업데이터는 무인증 로컬 도구 전제(운영 반영 시 접근통제 필요).
- (정리) A-1/A-2 스크립트·`fire_points.json`은 1회성 적재 산출물.
