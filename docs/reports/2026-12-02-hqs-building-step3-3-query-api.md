# 작업 보고서 — HQS 건물관리 서비스 3-3 화면 조회 API

- 일자: 2026-12-02 · 작업: 메인 세션 · 승인: 사용자 "바로 진행해줘"
- 설계: `docs/integration/hqs-building/04-design-api.md`
- 선행: 3-2 실기동 동기화 성공(15:45) — 실데이터가 있는 상태에서 검증

## 구현 엔드포인트 (Scalar 정렬 번호)

| 태그 | API | 데이터 |
|---|---|---|
| 00. 공통 | 00.01 `GET /floors` · 00.02 `GET /search` · 00.03 `GET /system/status` · 00.04 `GET /codes` | ✅ |
| 01. 좌석 | 01.01 `GET /seats` · 01.02 `/summary` · 01.03 `/stats` · 01.04 `/ranking` | ✅ |
| 02. 회의실 | 02.01 `GET /rooms`(목록·정원) ✅ · 02.02~02.04 summary·stats·ranking | ⏳ 형식만 (`usageDataAvailable=false`) |
| 03. 사물함 | 03.01 `/lockers/groups` · 03.02 `/groups/{id}`(번호 격자) ✅ · 03.03~03.05 summary·stats·unused | ⏳ 형식만 |
| 04. 복지시설 | 04.01 `GET /facilities` · 04.02 `/{id}`(팝업) · 04.03 `/summary` · 04.04 `/stats` · 04.05 `/reservation-status` | ✅ |
| 05. 혼잡도 | 05.01 `GET /congestion` · 05.02 `/{postId}/history` | ✅ |
| 99. 관리 — 보완 데이터 | 99.01~02 층 매핑 · 99.03~06 공간 보완(조회·저장·일괄·삭제) · 99.07~08 코드 표시명 | ✅ (X-Admin-Key) |
| 99. 관리 — 동기화 | 99.11 수동 실행(ALL 포함) · 99.12 일별 집계 · 99.13 로그 | (3-2, 번호만 변경) |

공통: `floor`(기본 ALL, 없는 코드는 404), `period`(TODAY·YESTERDAY·LAST_7D·LAST_30D·CUSTOM+from/to, 최대 366일). `RankOrder` TOP·BOTTOM.

## 계산 규칙 (구현 확정)

| 항목 | 규칙 |
|---|---|
| 좌석 상태 | CHECKED_IN → IN_USE, NOT_CHECKED_IN → RESERVED, 그 외 VACANT |
| 현재 사용률 | IN_USE / 노출 대상 × 100 (소수 1자리) |
| 기간 사용률 | 시간 버킷 중 **KST 8~19시**만 Σ사용 / Σ전체. ⚠ 설계의 "평일만"은 적용하지 않음(주말 조회 시 값이 비는 문제) — 기획 확인 N2 |
| 평균 사용시간 | 체크인 관측 스냅샷 수 × 5분 (±5분) |
| 좌석 순위 | 기간 내 이용 건(usageId) 수, 체크인 여부 무관. BOTTOM은 0건 포함 |
| 시설 운영 | 오늘 요일 운영시간 안이면 OPEN. **weekday 1=월 … 7=일(ISO)** — 실측상 피트니스센터가 6·7 휴무라 이렇게 판단(오토에버 문의 6번) |
| 시설 현재 이용 | 지금 진행 중인 비취소 예약 수(종료 :59 → +1분까지), 예약 1건 = 1명 |
| 시설 통계 | 예약 시작일 기준. 평균 이용시간 = 종료−시작+1분, 시설별 가중 평균. 시간대 = 예약이 걸친 시마다 1건 ÷ 일수 |
| Unity 키 | 보완 데이터 없으면 이름(좌석·회의실·사물함 그룹·시설명·혼잡 지점명) |
| 서비스 상태 | USAGE_SEAT 15분 · CONGESTION 5분 · RESERVATION 30분 · MASTER_* 26시간 안에 성공 → OK |

## 검증

| 항목 | 결과 |
|---|---|
| `gradlew test` | **41/41 PASS** (ApiDocsEndpointTest가 좌석 통계·시설 상세 경로를 스펙에서 확인) |
| SQL 69개 전수 | 실DB `hqs_building`(mpole)에서 PREPARE + 조회 SQL은 실데이터로 실행, 트랜잭션 ROLLBACK → **69/69 OK** |
| 실데이터 결과 예 | 11F 좌석 278석 중 사용 3·예약 2 / 검색 "11S" 78건 / 사물함 그룹 11C-L4 117칸 / 회의실 11F 18실 / B1 시설 6곳, 리차지존 14:30 `operating=false`(11~14시) / 피트니스 예약 11·취소 1·평균 90.9분 / 혼잡도 B1 3지점 |
| 실서버 HTTP 호출 | 미실시 — 사용자 재기동 후 Scalar에서 확인 필요 |

## 추가 수정 — Scalar 정렬

springdoc 2.8.13은 `com.scalar.maven:scalar:0.1.0`을 쓴다. 이 버전은 `enabled·path·url`만 지원해서 yml의 `scalar.tag-sorter`·`operation-sorter: alpha`가 무시됐고, 사이드바 태그가 뒤섞여 나왔다.
→ springdoc **2.8.17**로 올렸다(2.8.15부터 `scalar-webmvc` 0.5.x, 정렬 설정 지원, 2.8.x라 Boot 3.4 계열 유지). `ApiDocsEndpointTest`에 `/scalar` HTML의 `"tagsSorter":"alpha"`·`"operationsSorter":"alpha"` 검증을 추가했다 — 41/41 PASS.

## 미결

1. 회의실·사물함 이용 통계: 오토에버 이용정보 구조를 확보한 뒤 `db/04-…sql` + 동기화 + 해당 API 값 채우기(응답 형식은 그대로)
2. 기획 확인: N1(추이 차트 막대/선 의미), N2(기간 사용률 평일만 볼지), W3(시설 현황 정의), 혼잡도 화면(G1)
3. 3-4 인계: Unity 담당자용 문서(Scalar 주소, 화면↔API 대응표, 폴링 주기, Unity 키 규칙)
