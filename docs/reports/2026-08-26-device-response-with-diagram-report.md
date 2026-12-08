# 작업 보고서 — v2 시스템별 장비조회에 계통도 wiring 추가

- 작성일: 2026-08-26
- 승인: `qa/change-requests/2026-08-26-device-response-with-diagram-wiring.md`
- 결정: ① 연결된 모든 wiring ② segments 포함 ③ @JsonUnwrapped 펼침
- 모듈: hana-digitaltwin (device · systemDiagram)

## 변경 (컴파일 PASS, EXIT 0)
### 신규
- `device/dto/DeviceWiringResponse`: 디바이스 관점 배선 1건. wiringId/name/type/color/sortOrder,
  direction(FROM|TO), counterpartDeviceId·Name, diagramId·Name, `List<WiringSegment> segments`.
  `from(SystemDiagramWiring, thisDeviceId)` 로 방향/상대편 계산.
- `device/dto/DeviceResponseWithDiagram`: `@JsonUnwrapped DeviceResponse device` + `List<DeviceWiringResponse> wirings`.
- `systemDiagram/repository/SystemDiagramWiringRepository`: `findConnectedToDevices(ids)` —
  `join fetch fromDevice/toDevice/diagram`, `where fd.deviceId in :ids or td.deviceId in :ids` (배치 1쿼리).

### 수정
- `device/service/DeviceService`:
  - `SystemDiagramWiringRepository` 의존성 추가.
  - `getDevicesWithDiagramBySystemId` / `...BySubSystemId`: 기존 조회 재사용 → `attachWirings`.
  - `attachWirings(Page<DeviceResponse>)`: 페이지 id 수집 → wiring 배치조회 → from·to(페이지 내 id만) 그룹 → map.
- `device/api/DeviceBySystemController`: v2 반환형 `PageResponse<DeviceResponseWithDiagram>`, 새 서비스 메서드 호출. v1 무변경.

## 무영향
- v1 `/device-system/devices` 무변경. 조회 전용 → 쓰기/스키마/DB 마이그레이션 없음.
- 페이지당 wiring 조회 1쿼리(디바이스당 아님), from/to/diagram join fetch 로 N+1 방지.

## 리스크/스모크
- **@JsonUnwrapped(record) 직렬화**: 컴파일은 통과하나 JSON 펼침은 런타임 확인 필요 — v2 응답이 device 필드 top-level + wirings 배열로 나오는지 실기동 확인.
- from/to 양방향 배선이 각 디바이스에 direction/counterpart 로 노출, segments 포함, wiring 없는 디바이스는 `[]`.
- 페이징 메타(total/page) 유지(`page.map`).

## 검증
- `:hana-digitaltwin:compileJava` PASS. 실기동 스모크 위 항목.
