# SOP 서버 도메인/저장 설계 (신규 — JSONB 문서 방식)

- 작성일: 2026-07-24
- 상태: 설계 초안. **신규 구현 방향 확정(JSONB 문서, Option A).** 구현은 승인 게이트.
- 선행: `2026-07-24-sop-template-spec-v2.md` (v2 스펙)
- 전제: 기존 `sop` 패키지(정규화 Template/Step/Item/Button + 런타임)는 **초기 스캐폴딩**이며
  실사용 데이터 없음 → **v2 기준으로 새로 구성**하고 기존 코드는 대체/정리(§8).
- 범위: 저장 전략·도메인·API. 이벤트↔템플릿 바인딩은 다음 단계(§10).

---

## 1. 저장 전략 결정 — JSONB 문서 (Option A)

SOP 템플릿은 태생이 **SDUI 문서**(v2 `components[]`)다. 저작 구조를 정규화 테이블로 쪼개지
않고 **JSONB 한 컬럼에 문서째 저장**한다.

| | 채택: JSONB 문서 (A) | 미채택: 정규화 테이블 (B) |
|---|---|---|
| v2 적합성 | Web이 만든 JSON 그대로 저장·렌더(1:1) | 평탄스트림/Group을 rigid 트리에 욱여넣음 |
| 확장성 | 컴포넌트 추가 = 스키마 변경 없음 | 컴포넌트마다 컬럼/테이블 증가 |
| 런타임 | 스냅샷=body 복사로 단순 | 트리→스냅샷 변환 필요 |
| 하드 FK | 없음(device 등 직접 참조 없음) → 정규화 이점 없음 | 정규화 이점이 낮음 |
| 쿼리 | "CALL 쓰는 템플릿" 컬럼 쿼리 불가(대개 불필요) | 가능(그러나 SOP엔 거의 불필요) |
| 안전성 | 저장 시 **타입드 DTO 역직렬화 + 규칙 검증**으로 확보(§6) | 스키마가 강제 |

> **결론: JSONB 문서(A).** 유연성·v2 정합·총복잡도에서 우위. 안전성은 서버 검증으로 보완.

---

## 2. 도메인 / 테이블

### 저작(설계)
**`tbl_sop_template`**
| 컬럼 | 타입 | 제약 | 비고 |
|---|---|---|---|
| template_id | bigint IDENTITY | PK | |
| template_code | varchar(100) | NOT NULL, UNIQUE | 예: `FIRE_DETECT` |
| template_name | varchar | NOT NULL | |
| description | text | | |
| active | boolean | NOT NULL, 기본 true | soft delete |
| title | varchar | | SOP 패널 제목 |
| revision | int | NOT NULL, 기본 1 | `body` 저장 시 +1(진행 인스턴스 고정용) |
| **body** | **jsonb** | NOT NULL | **v2 `components[]` 문서 전체** |
| created_at / updated_at | timestamptz | | `DateEntity` 상속 |

> `timeout_minutes` 등 런타임 파라미터가 필요하면 `body` 최상위 또는 별도 컬럼으로.
> MVP는 template 레벨 메타 최소화, 나머지는 `body`에.

### 런타임(실행/이력)
**`tbl_sop_instance`** — 이벤트 발생 시 1건 생성, 구조 고정(스냅샷)
| 컬럼 | 타입 | 비고 |
|---|---|---|
| instance_id | bigint IDENTITY PK | |
| event_id | bigint | NOT NULL, UNIQUE(이벤트 1:1) |
| template_id | bigint | FK → template |
| locked_revision | int | 생성 시점 revision 고정 |
| **structure_snapshot** | jsonb | 생성 시점 `body` 복사(불변) |
| **result** | jsonb | **결과 스냅샷(방식 B, 아래)** — 실행 중 일어난 결과를 한 번에 저장 |
| status | varchar(32) | `PENDING/IN_PROGRESS/COMPLETED/TIMEOUT/CANCELLED` |
| current_step_no | int | |
| result_status | varchar(32) | 종료 결과(예: FALSE_ALARM) |
| started_at / timeout_at / completed_at | timestamptz | |
| handled_by_user_id | bigint | |

> **결과 저장 방식 = B (result JSONB 한 방, 확정)**. 클릭마다 로그 행(방식 A)을 남기는 대신,
> 그 SOP 실행에서 일어난 **모든 결과를 `tbl_sop_instance.result`(jsonb) 하나에 통째로 저장**한다
> (진행 중/완료 시 PUT). 형태(미리보기 런타임 상태를 직렬화):
> ```json
> {
>   "stepStates": { "1":"SUCCESS", "2":"SUCCESS", "3":"PENDING", "4":"LOCKED" },
>   "checked":    { "s1i0": true, "s1i2": true, "s2i0": true },
>   "chosen":     { "s1i2": "화재발생" },
>   "log": [
>     { "at":"...", "stepNo":1, "key":"s1i2", "componentType":"BUTTON_GROUP",
>       "event":"SELECT", "value":"화재발생", "actionKind":"GOTO_STEP", "target":2 }
>   ],
>   "resultStatus": null, "updatedAt":"..."
> }
> ```
> - key = 컴포넌트 위치 키 `s{stepNo}i{childIndex}`(그룹 내부 `s{no}g{groupId}i{j}`). id 없이 안정 지목.
>   (ButtonOption `id`가 있으면 key 대신 id 사용 가능 — 선택.)
> - server는 result를 **자유 JSONB(Map)로 저장만**(엄격 검증 X, 클라 산출물). 감사 세밀도가 더
>   필요하면 `tbl_sop_action_log`(방식 A)를 추가로 얹는다.
> - **게이팅 `check`도 이 result 안의 런타임 상태**이며 템플릿 body에는 저장하지 않는다(§4).

**`tbl_sop_instance_state`** — 컴포넌트 완료/진행 상태 (인스턴스별)
| 컬럼 | 타입 | 비고 |
|---|---|---|
| id | bigint IDENTITY PK | |
| instance_id | bigint | (FK 아님, ID 참조) |
| **component_id** | varchar | v2 컴포넌트 `id`(§4) |
| completed | boolean | COMPLETE_ACTION/체크 완료 |
| completed_at / completed_by | | |
| UNIQUE(instance_id, component_id) | | |

**`tbl_sop_action_log`** — 버튼/액션 이력(감사)
| 컬럼 | 타입 | 비고 |
|---|---|---|
| log_id | bigint IDENTITY PK | |
| instance_id | bigint | |
| component_id / option_label | varchar | 어떤 버튼/컴포넌트 |
| action_kind | varchar(32) | v2 ActionKind 문자열 |
| request_payload / response_payload | jsonb | |
| result | varchar(16) | |
| actor_user_id | bigint | |
| created_at | timestamptz | |

> 런타임 3종은 서로 **JPA 연관 없이 ID 값 참조**(느슨 결합) — 스냅샷 기반이라 원본 template
> 변경에 영향받지 않음.

---

## 3. 엔티티 스케치 (핵심)

```java
@Entity @Table(name = "tbl_sop_template")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SopTemplate extends DateEntity {
    @Id @GeneratedValue(strategy = IDENTITY)
    @Column(name = "template_id") Long templateId;

    @Column(name = "template_code", nullable = false, unique = true, length = 100)
    String templateCode;
    @Column(name = "template_name", nullable = false) String templateName;
    @Column(columnDefinition = "TEXT") String description;
    @Column(nullable = false) @Builder.Default Boolean active = true;
    String title;
    @Column(nullable = false) @Builder.Default Integer revision = 1;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "body", columnDefinition = "jsonb", nullable = false)
    SopTemplateBody body;   // 아래 타입드 모델(역직렬화·검증용)
}
```

`body`는 `Map<String,Object>`가 아니라 **타입드 모델**로 매핑해 저장 시 검증까지 얻는다:
```java
public record SopTemplateBody(int version, List<SopNode> components) {}
// SopNode = STEP 컴포넌트 | 콘텐츠 컴포넌트 | Group (다형)
//  - Jackson 다형 역직렬화: componentType 필드로 분기 + group 노드는 "group" 키로 분기
```
> Jackson `@JsonTypeInfo`/커스텀 디시리얼라이저로 `componentType`(STEP/LABEL/…)·`group`을 분기.

---

## 4. 컴포넌트 식별자 & StepState (런타임)

- 런타임 상태(`instance_state`/`action_log`)가 특정 컴포넌트를 가리키려면 **안정적 `id`** 필요.
  → 저장 시 서버가 **완료 토글/STEP 등 상태 있는 컴포넌트에 `id` 자동 부여**(없으면 `s{no}c{idx}`).
- `body`는 **저작 초기 상태(state)** 만 가짐. 실제 진행은 인스턴스에서 계산:
  `LOCKED / PENDING / SUCCESS / SKIPPED`(v2 §4.6 전이 규칙 그대로).
  현재 STEP·완료·GOTO 이력으로 4값 산출해 런타임 페이로드에 실어 내림.

---

## 5. API 설계 (신규 세트, `ApiResponse<T>` 래핑)

### 저작 `/api/sop/templates`
| 메서드 | 경로 | 요청 | 응답 | 용도 |
|---|---|---|---|---|
| GET | `/api/sop/templates` | `?activeOnly` / 페이지 | Summary[] (또는 PageResponse) | 목록 |
| GET | `/api/sop/templates/{id}` | — | `{메타 + body(v2 문서)}` | 상세(문서 포함) |
| POST | `/api/sop/templates` | `{code,name,description}` | Summary | 생성(빈 `components:[]`) |
| PUT | `/api/sop/templates/{id}` | `{name,description,active}` | — | 메타 수정 |
| DELETE | `/api/sop/templates/{id}` | — | — | soft(active=false) |
| **PUT** | `/api/sop/templates/{id}/body` | v2 `{version,components[]}` | 저장된 body | **문서 저장 + 검증 + revision+1** |

### 런타임 `/api/sop/instances`
| 메서드 | 경로 | 용도 |
|---|---|---|
| GET | `/api/sop/instances/{id}` | 진행상태 반영 페이로드(StepState 4값 포함) |
| POST | `/api/sop/instances/{id}/components/{componentId}/complete` | 완료 토글 |
| POST | `/api/sop/instances/{id}/buttons/click` | 버튼 클릭 → ActionKind 처리(GOTO/CLOSE/BROADCAST…) |
| (서비스) | `createInstance(eventId, template)` | 이벤트 발생 시 인스턴스 생성(스냅샷 고정) |

### 메타/토큰 (Web·Unity 동기화)
| 메서드 | 경로 | 용도 |
|---|---|---|
| **GET** | `/api/sop/meta` | enum 메타 — 각 enum을 `{값: 설명}` map으로. `variant`는 `{값: hex}`(색 팔레트 겸용). componentType/actionKind/variant/stepState/completionState. (`design-tokens` 별도 없음 — variant map이 팔레트) |

---

## 6. 검증 규칙 (저장 시, 서버)

`PUT /body` 처리에서 `SopTemplateBody`로 역직렬화 후:
1. 모든 `componentType`/`action.kind`가 알려진 enum(모르면 400).
2. `Group`은 중첩 불가·내부 `STEP` 불가·leaf 콘텐츠 5종만.
3. `GOTO_STEP.target`이 존재하는 `STEP.no`.
4. `STEP.no` 유일 + 최소 1개 STEP.
5. 완료 토글/STEP 컴포넌트에 `id` 존재(없으면 자동 부여).
6. `variant`가 팔레트 값.
- 위반 시 `ApiResponse` 에러(400) + 사유. (기존 `GlobalExceptionHandler` 활용)

---

## 7. Java enum (서버 권위)

`/api/sop/meta`로 노출:
- `ComponentType`: `STEP, LABEL, COMPLETE_ACTION, BUTTON_GROUP, PHONE_CONTACT, NOTE`
- `ActionKind`: `GOTO_STEP, CALL, BROADCAST, MARK_COMPLETE, CLOSE, NONE`
- `Variant`: `PRIMARY, SUCCESS, DANGER, WARN, INFO, NEUTRAL`
- `StepState`: `LOCKED, PENDING, SUCCESS, SKIPPED`
- `CompletionState`: `PENDING, DONE`
- `ConditionKind`: `ALWAYS, PREV_ACTION, STEP_STATE`

> `LayoutDirection` 삭제 — BUTTON_GROUP은 항상 가로 배치라 `layout` 자체를 두지 않는다.
> 응답 직렬화는 `@JsonInclude(NON_NULL)` — 값 없는 필드는 키가 생략된다.

Variant→hex 팔레트는 enum 아닌 **데이터**(design-tokens).

---

## 8. 기존 `sop` 스캐폴딩 처리

실사용 없음 → v2 기준으로 재구성. **제거/대체 대상**:
- 엔티티: `SopStep`, `SopStepItem`, `SopButton`, `SopTransition`(정규화 저작) — **제거**.
  `SopTemplate`은 `body` 중심으로 재작성, 런타임 3종은 v2에 맞게 재구성.
- enum: `SopItemType`, `SopButtonActionType` → v2 `ComponentType`/`ActionKind`로 대체.
- 서비스: `saveStructure`(정규화) → `saveBody`(문서+검증). `SopSnapshotService`는 `body`
  복사로 대폭 축소. `SopRuntimeService`는 StepState 4값·컴포넌트 id 기준으로 재작성.
- DTO: 정규화 트리 DTO → v2 `SopTemplateBody` 타입드 모델.
- **샘플로더**: `SopFireSampleLoader`를 **v2 body(JSON) 주입** 방식으로 교체(화재감지 = 미리보기
  HTML의 예시 JSON과 동일 구조).
- ddl-auto=update는 구 테이블을 자동 삭제 안 함 → **은퇴 테이블 DROP은 명시 마이그레이션**(database-agent).

---

## 9. 구현 순서 (승인 게이트 · 담당)

1. spring-backend-agent: `SopTemplate.body`(타입드) + `SopTemplateBody` 모델 + Jackson 다형 매핑.
2. spring-backend-agent: `saveBody` + 검증(§6) + `PUT /body` + `/meta` + `/design-tokens`.
3. spring-backend-agent: 런타임(Instance/state/log) v2 재구성(StepState 4값, 컴포넌트 id, createInstance/complete/click).
4. spring-backend-agent: `SopFireSampleLoader` v2 body 주입으로 교체.
5. database-agent: `body` 컬럼 + 구 정규화 테이블 DROP(백업) 마이그레이션.
6. QA + 실기동 통합테스트(저장→인스턴스 생성→버튼/완료→종료).

> 전부 기존 소스/스키마 변경 → **승인 필수**. 이 문서는 설계까지.

---

## 10. 다음 단계 / 남은 확인

- **이벤트 ↔ 템플릿 바인딩**: `SopInstance.event_id`가 연결점. "이벤트 타입 → 템플릿" 매핑
  (`tbl_sop_event_binding` 또는 `template_code` 규칙)은 별도 설계.
- Variant→hex 팔레트 실제 값 확정(Unity 역추출).
- 확인 필요: `body` 컬럼명(`body` 신규 권장) · `timeout` 등 런타임 파라미터를 컬럼 vs body에 둘지.
