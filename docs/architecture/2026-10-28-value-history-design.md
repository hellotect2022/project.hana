# 장비 값 이력 — 장비 단위 JSONB 스냅샷 (확정 설계)

- 작성: 2026-10-28
- 상태: **구현 완료 · 배포 전** (DB SQL 미실행, event 서버 `hdt.value-history.enabled=false`)
- 대체: [2026-10-26-point-value-history-design.md](2026-10-26-point-value-history-design.md) (포인트별 테이블안, 폐기)

## 1. 결정 사항 (2026-10-28 사용자 확정)

| 항목 | 결정 |
|---|---|
| 형식 | 장비 단위 JSONB 한 행 — `tbl_device_current_value.points` 그대로. AI 분석에 입력 형식 그대로 넣기 위함. 포인트별로 쪼개면 다시 합쳐야 해서 기각 |
| 저장 이유 | `PERIODIC` 5분 주기 / `CHANGE` 지정 태그 값 변화 즉시 / `EVENT` 이벤트 발생 즉시 — 한 테이블, `trigger_type` 으로 구분 |
| 중복 방지 | PERIODIC 은 지난 저장 이후 새 값(현재값 `updated_at`)이 들어온 장비만. Kafka 가 끊기면 0행 |
| 이벤트 | **발생할 때만**(새 발생·재활성). 해소·확인 때는 저장 안 함 |
| historyMode 기본 | `PERIODIC` (기존 기본 CHANGE 에서 변경. 저장된 값은 전부 null 이라 옮길 데이터 없음) |
| 보존 | 1년. 관리자 > 로그 보관 기간 > `DEVICE_VALUE_HISTORY` 에서 일수 설정, 매일 03시 삭제 |
| 압축 | 30일 지난 청크. 압축돼도 SELECT 는 그대로 된다 |

## 2. 흐름 (hana-event `ValueHistoryService`)

```
Kafka → CurrentValueService(MERGE) 커밋 ──→ onCurrentValueWritten: CHANGE 태그 값 비교
                                              └ 바뀐 장비 → 1초 묶음 → 현재값에서 복사 (CHANGE)
5분 정각 cron ───────────────────────────→ updated_at > state.last_source_at 인 장비만 복사 (PERIODIC)
EventEvaluationPipeline 발생·재활성 ──────→ 2초 뒤 그 장비 복사, event_id 포함 (EVENT)
```

- 복사는 한 SQL 문장(쓰기 CTE): 현재값 → `tbl_device_value_history` INSERT → `tbl_device_value_history_state` 갱신. 원자적
- `historyMode=NONE` 태그는 복사할 때 JSON 에서 뺀다
- `created_at`: PERIODIC = 분 단위로 내린 정각(10:05:00), CHANGE = 저장 시각, EVENT = 이벤트 발생 시각
- `source_updated_at` = 현재값 `updated_at`(원본 시각)
- CHANGE 직전 값은 메모리에만 둔다. 기동 후 처음 본 값은 바뀜으로 치지 않는다(재기동 직후 폭증 방지) → 재기동 사이 변화는 다음 PERIODIC 에 들어간다
- EVENT 2초 지연: 평가 파이프라인과 현재값 병합은 따로 돌아서, 바로 찍으면 방금 값이 아직 현재값에 없을 수 있다
- 88 검증(트랜잭션+ROLLBACK): 첫 실행 10,122대 0.13초, 변화 없을 때 0행, 3대 변경 시 3행

## 3. DB (`hana-digitaltwin/scripts/current-value/2026-10-28-value-history-periodic.sql`)

- `tbl_device_value_history` + `source_updated_at`, `trigger_type`, `event_id` / TRUNCATE(기존 0건) 후 하이퍼테이블(1일 청크)
- 압축: segmentby `device_id`, orderby `created_at DESC`, 30일 정책
- `tbl_device_value_history_state(device_id PK, last_source_at, last_saved_at)` 신규
- `tbl_log_retention_policy` 의 `DEVICE_VALUE_HISTORY` 행(88 에는 이미 365일 행 있음, 없을 때만 INSERT)

## 4. 설정 (hana-event `application.yml`)

```yaml
hdt.value-history:
  enabled: false            # SQL 실행 후 true
  periodic-cron: "0 */5 * * * *"
  change-buffer-ms: 1000
  event-delay-ms: 2000
```

## 5. digitaltwin · 관리 웹

- 조회 API `GET /api/device/{deviceId}/value-history` 그대로. 응답에 `sourceUpdatedAt`, `triggerType`, `eventId` 추가
- 보존 삭제: `DeviceValueHistoryPurgeService` — `drop_chunks(older_than)`, 트랜잭션 밖(실패가 로그 정리를 되돌리지 않게). `LogRetentionService.purgeExpiredLogs` 에서 호출
- 스키마 `historyMode`: PERIODIC(기본, null 저장) / CHANGE / NONE
- 웹: 카테고리 관리 "이력 저장" 선택지 3개(5분 주기 / 주기+변화 시 / 안 함), 값 이력 화면에 저장 이유·원본 시각 열, 로그 보관 기간 "지금 정리" 결과에 값 이력 삭제 일수

## 6. 알려진 한계

- 장비 하나에서 같은 시각에 이벤트가 여럿 나면 PK(device_id, created_at)가 겹쳐 첫 건만 남는다
- 보존 삭제는 하루 단위 청크라 최대 하루치가 더 남는다
- 값이 늘 조금씩 변하는 측정 태그를 CHANGE 로 두면 장비당 초당 1행까지 늘 수 있다 — 상태·ON/OFF 태그에만 쓸 것
