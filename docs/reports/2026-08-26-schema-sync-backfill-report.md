# 작업 보고서 — 스키마 sync 누락 포인트 백필(정합 보장)

- 작성일: 2026-08-26
- 승인: 대화 내 제안(B안) 후 사용자 "B로 해줘"
- 모듈: hana-digitaltwin (`device/service/DevicePointSchemaSyncService`)

## 배경 (구멍)
`syncForCategory` 는 old/new 스키마 태그 **집합 차이**로만 delete/rename/update/insert 를 분류하고, 각 장비에
실제 device_point 행이 있는지는 보지 않는다.
- rename/update 는 **UPDATE 문** → 해당 포인트가 누락된 장비엔 0행 갱신, **생성 안 됨**.
- insert 만 생성(NOT EXISTS)이나 **완전 신규 태그일 때만** 호출.
→ 기존 태그를 수정/이름변경해도 누락 장비엔 포인트가 안 생기는 정합 구멍.

## 변경
1. 각 블록(삭제/이름변경/갱신/신규)에 "무엇을 검증하고 무엇을 하는지" 한 줄 주석 추가.
2. **백필 패스 추가(B안)**: 루프 마지막에 `tagsToUpdate ∪ renamedNewTags` 대상으로
   `assertNoInsertKeyConflict` 후 `bulkInsertByCategoryIdAndTag`(NOT EXISTS) 재실행.
   - 멱등: 이미 가진 장비는 NOT EXISTS 로 스킵, 누락 장비만 생성.
   - `tagsToInsert` 는 위에서 전수 생성되므로 백필 대상에서 제외.

## assert 유지 근거
`existsPointKeyConflictOnInsert` 는 "그 태그가 없어(insert 대상) + 같은 point_key 가 다른 태그로 이미 존재" 하는
경우만 잡는다. 보유 장비는 조건에서 제외 → **백필에서 오탐 없음**, 진짜 point_key 충돌만 차단(insert 경로와 동일 안전성).

## 동작 결과
스키마 저장 시 delete/rename/update/insert 후, 카테고리 내 **모든 장비가 현재 스키마의 모든 태그 포인트를 보유**하도록
정합 보장(누락분 자동 생성). @Transactional 내 실행 — 충돌 시 전체 롤백(기존 insert 경로와 동일).

## 검증
- `:hana-digitaltwin:compileJava` PASS(EXIT 0).
- 스모크: 한 장비의 특정 태그 포인트를 수동 삭제 → 스키마에서 그 태그(속성/이름) 수정 저장 → 누락 포인트 재생성 확인.
  기존 보유 장비 중복 생성 없음(NOT EXISTS). 진짜 키 충돌 시 예외/롤백.
