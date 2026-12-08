# 작업 보고서 — 포인트 매핑 1:N 팬아웃 (A안)

- 작성일: 2026-08-24
- 승인: `qa/change-requests/2026-08-24-point-mapping-1toN-fanout-A.md`
- 모듈: hana-gateway(ingestion/init) · hana-digitaltwin(device)

## 결과 (두 모듈 컴파일 통과)
하나의 외부신호 `(ref_device_code, ref_point_code)` 를 여러 device_point(여러 device)로 팬아웃(1:N). A안(비정규화): ref 컬럼은 tbl_device_point 유지, 조합 유니크만 제거.

## 변경
### hana-gateway
- `init/InitDevicePointDataService`: `Map<String,DeviceRawPointData>` → **`Map<String,List<…>>`**, `toConcurrentMap(last-wins)` → **`groupingByConcurrent`**, `getPoint` → **`getPoints`(List)**.
- `ingestion/dbview/DbViewBundleService`: `mapMulti` 단건 accept → **`getPoints` List for 순회 accept**(신호 1건 → device 수만큼 방출). `groupingBy(deviceId)` 그대로.
### hana-digitaltwin
- `device/entity/DevicePoint`: `uk_point_ref` 제거(주석 근거). `uk_point_key` 유지.
- `device/service/DeviceService#updateDevicePointRefMappings`: DB 조합중복 거부 블록 제거.
- `device/service/DevicePointMappingExcelService#validateAndApply`: 파일내(`seenRefInFile`)·DB 조합중복 검사 제거. both-or-neither·point_key 존재 검증 유지.
### DB (수동)
- `scripts/point-mapping/2026-08-24-drop-uk-point-ref.sql` — `ALTER TABLE core.tbl_device_point DROP CONSTRAINT IF EXISTS uk_point_ref;`

## 무영향 확인
- ref 컬럼이 tbl_device_point 에 남아 대시보드 기구현황·제어·command·포인트 조회의 ref 읽기 **계약/로직 무변경**.
- 게이트웨이 `getPoint`·중복검증 메시지 잔여 참조 0건(grep). 제거된 `findByRef…AndPointIdNot` 은 dup-check 외 소비처 없음.

## 검증
`:hana-digitaltwin:compileJava :hana-gateway:compileJava` PASS. QA: `qa/reports/2026-08-24-qa-point-mapping-fanout.md`.
