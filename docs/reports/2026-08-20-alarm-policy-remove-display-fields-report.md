# 작업 보고서 — 알람 정책 ⑤ 제거 + effect enum화

- 작성일: 2026-08-20
- 승인: `qa/change-requests/2026-08-20-alarm-policy-remove-display-fields-plan.md`
- 모듈: hana-digitaltwin alarm, hana-event alarm, 프론트(05-06)

## 결과 (두 모듈 컴파일 통과)
정책단위 `displayType`/`sopTemplateId`/`effectEnabled`(⑤ 경보표시·SOP템플릿·3D on/off) 제거, 레벨별 `effect` 를 자유입력 String → **`AlarmEffect` enum** 으로 전환. 표시 조립은 레벨별 `outputs` 전용(레거시 fallback 제거).

## 백엔드
### digitaltwin
- 신규 `entity/AlarmEffect`(NONE 없음 / BLINK 깜박거림 / COLOR_CHANGE 색전환 / PULSE 펄스).
- `AlarmPolicy`/`AlarmHistory`: 3필드 제거. `AlarmPolicyLevel`/`AlarmHistory.effect` String→AlarmEffect.
- DTO: `AlarmPolicyRequest`/`AlarmPolicyResponse`/`AlarmHistoryResponse` 3필드 제거, effect→AlarmEffect.
- `AlarmPolicyService`: create/update 의 3필드 set 제거(+EventDisplayType import 제거).
- `AlarmHistoryService`: `legacyChannels`·buildSop fallback 제거 → outputs 전용(out==null 시 channels empty/sop null).
- `AlarmMetaResponse`: `displayType` 맵 제거 + **`effect` 맵 추가**(enum name→설명) — 프론트 dropdown 옵션.
### hana-event
- `AlarmPolicyReader`(SELECT 3컬럼 제거)·`PolicyView`/`PolicyIndex`·`AlarmPolicyCache`·`AlarmEvaluator`·`AlarmEvaluationPipeline`·`AlarmHistoryWriter`(INSERT 3컬럼/bind 제거). `effect` 는 String 통과 유지.

## 프론트 (react-frontend-agent, 빌드 통과)
- `AlarmEventPolicyModal` ⑤ 섹션 제거, 레벨 effect **dropdown(meta.effect)**, payload 3필드 제거.
- `AlarmEventPolicyPage` "경보 표시" 컬럼 제거. `alarmMetaService`/`alarmPolicyService` 타입 정리.

## 경위(절차 메모)
- 백엔드 위임 에이전트가 **중간 중단(사용자 kill)** → 부분반영·컴파일 FAIL 상태였음. 사용자 지시(a)로 남은 파일(AlarmPolicyService/Response, AlarmHistoryResponse, AlarmMetaResponse effect 맵)을 메인 세션이 정리해 완성. AlarmHistoryService 는 중단 전 이미 정리돼 있었음.

## 제외(미변경)
- `EventDisplayType` enum 및 `event` 도메인(EventRule/EventInstance/EventInstanceService) — alarm 과 별개(대체됐으나 코드 살아있음). 별도 정리 대상.

## 검증
두 모듈 `compileJava` PASS. QA: `qa/reports/2026-08-20-qa-alarm-remove-display.md`.
