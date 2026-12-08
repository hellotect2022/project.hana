# SOP 동적 템플릿 스펙 (SDUI) — 정식 정의서

- 작성일: 2026-07-23
- 상태: 스펙 확정 초안 (구현 전 참조 기준)
- 배경/결정 근거: `2026-07-23-sop-dynamic-template-sdui.md` (UXML 기각→SDUI 채택, 통제권 스펙트럼, ENUM/레지스트리 결정)
- 이 문서의 목적: **Web(저작) · Server(저장/검증) · Unity(렌더)가 공유하는 단일 계약**을
  알아보기 쉽게 재정리. 컴포넌트 종류·값·속성·예시 JSON·미리보기까지 한 곳에.

---

## 1. 한 줄 개념

> Web은 **"SOP 의미 모델(JSON)"** 만 만들고, Unity는 그 JSON을 자기 UI로 **렌더**한다.
> 디자인은 픽셀이 아니라 **의미 토큰(variant/size/theme)** 으로 통제 → Unity 출력이 결정적.

---

## 2. 기본 규칙 (통일 규약)

모든 JSON은 아래 규약을 **예외 없이** 따른다.

| # | 규칙 | 예 |
|---|---|---|
| R1 | **필드명 = 대응 ENUM의 camelCase** | `componentType`, `actionKind`는 `action.kind` |
| R2 | **닫힌 집합 값 = ENUM 상수(UPPER_SNAKE)** | `"LABEL"`, `"DANGER"`, `"GOTO_STEP"` |
| R3 | **동작은 항상 `action` 객체** `{ kind, target?, payload? }` | `{ "kind": "CALL", "payload": { "number": "..." } }` |
| R4 | **조건부 노출은 항상 `showWhen` 객체** `{ kind, ... }` | `{ "kind": "PREV_ACTION", "prevAction": "..." }` |
| R5 | **색은 의미 토큰(`variant`)로만 지정.** 실제 hex는 `theme`가 해석 | `"variant": "DANGER"` (hex 직접 금지) |
| R6 | **크기·간격은 토큰**(px 직접 금지) | `"size": "MD"`, `"gap": 2` |
| R7 | 문자열 텍스트(`text`, `title`, `label`, `orgName` 등)는 자유 문자열 | `"화재 신호 위치 확인"` |
| R8 | 알 수 없는 `componentType`/`kind` 값은 **저장 시 검증에서 거부** | — |

---

## 3. 계층 구조

```
Template (상황 1건 = 화재감지 등)
 ├─ theme            ← 색 팔레트 프리셋(ThemeKey)
 └─ steps[]          ← STEP 목록
     └─ Step
         ├─ complete?          ← 헤더 우측 "완료" 버튼(선택)
         └─ components[]       ← 본문 블록
             └─ Component      ← 6종(§5)
                 ├─ action?    ← 상호작용 동작
                 └─ showWhen?  ← 조건부 노출
```

---

## 4. ENUM 카탈로그 (닫힌 집합 = Server Java enum)

> 아래는 전부 서버 enum. `GET /api/sop/meta` 로 목록 노출 → Web/Unity 동기화.
> `ThemeKey`만 예외(데이터, `GET /api/sop/design-tokens`).

### 4.1 ComponentType — 컴포넌트 종류 (6종)
| 값 | 의미 |
|---|---|
| `LABEL` | 지시문/설명 텍스트 |
| `BUTTON_GROUP` | 선택 버튼 묶음(분기·액션) |
| `PHONE_CONTACT` | 기관명 + 전화번호 + 다이얼 |
| `COMPLETE_ACTION` | 작업행 + 완료 토글 버튼 |
| `CONDITIONAL_NOTE` | 조건부 안내 문구 |
| `MEDIA_REF` | CCTV 등 미디어 참조 |

### 4.2 ActionKind — 동작 종류
| 값 | 의미 | payload |
|---|---|---|
| `GOTO_STEP` | 특정 STEP으로 분기 | (`target` 사용) |
| `CALL` | 전화 다이얼 | `number` |
| `BROADCAST` | 방송/텔레폰페이징 송출 | `channel?` |
| `MARK_COMPLETE` | 완료 처리(토글) | — |
| `OPEN_CCTV` | CCTV 화면 열기 | `cctvId?` |
| `CLOSE` | 패널/절차 종료 | — |
| `NONE` | 동작 없음(표시 전용) | — |

### 4.3 Variant — 의미색 (theme이 실제 hex로 해석)
| 값 | 의미 | 화면 예 |
|---|---|---|
| `PRIMARY` | 기본 강조 | — |
| `SUCCESS` | 정상/진행(teal) | 화재발생, 화재진압 완료 |
| `DANGER` | 위험/경보(red) | 비상상황, 화재진압 불가 |
| `WARN` | 주의(amber) | — |
| `INFO` | 정보(blue) | 오작동확인 |
| `NEUTRAL` | 비활성/보조(gray) | 완료(pending) |

### 4.4 그 외 ENUM
| ENUM | 값 | 기본 |
|---|---|---|
| `Size` | `SM` `MD` `LG` | `MD` |
| `Emphasis` | `TITLE` `BODY` `CAPTION` | `BODY` |
| `StepState` (STEP 생애주기) | `LOCKED` `PENDING` `SUCCESS` `SKIPPED` | `LOCKED` |
| `CompletionState` (개별 완료토글) | `PENDING` `DONE` | `PENDING` |
| `LayoutDirection` | `ROW` `COLUMN` | `ROW` |
| `ConditionKind` | `ALWAYS` `PREV_ACTION` `STEP_STATE` | `ALWAYS` |
| `MediaSource` | `CCTV` | — |

> **`icon`은 ENUM이 아니다** — 이모지/기호 **자유 문자열**(예: `">"`, `"☎"`, `"🔔"`)을
> 그대로 렌더한다. 렌더러는 매핑 없이 문자열을 출력만 한다.

### 4.5 ThemeKey (ENUM 아님 — 데이터)
`DEFAULT` · `FIRE` · `FLOOD` · `POWER` · `SECURITY` … (재배포 없이 추가)

### 4.6 STEP 생애주기(`step.state`) — 의미 & 전이 규칙

상태는 **`step.state`** 에 둔다(모든 STEP이 가짐). `complete`는 헤더 완료버튼 정의일 뿐
상태를 담지 않는다.

| 값 | 의미 | 표시 |
|---|---|---|
| `LOCKED` | 비활성(아직 진입 전) | 흐림 + 🔒, 상호작용 불가 |
| `PENDING` | 활성이나 아직 완료 아님(현재 진행할 STEP) | 주황 강조, 상호작용 가능 |
| `SUCCESS` | 완료됨 | 배지 초록 ✓ |
| `SKIPPED` | `GOTO_STEP`으로 **지나쳐서 건너뛴** STEP | 회색 ⤼ + "건너뜀", 상호작용 불가 |

> `LOCKED`(아직 도달 못함)와 `SKIPPED`(지나쳐서 안 함)는 화면상 둘 다 잠금이지만
> **이력상 의미가 다르다**(감사 목적). 데이터로 구분해 저장한다.

**전이 규칙(런타임):**
- 초기값은 JSON의 각 `step.state` 그대로. 보통 **첫 STEP=`PENDING`, 나머지=`LOCKED`**.
- 현재 STEP에서 액션 수행 시:

| 액션(`action.kind`) | 현재 STEP | 다음 대상 |
|---|---|---|
| `MARK_COMPLETE` / `BROADCAST` | → `SUCCESS` | **바로 다음 STEP** → `PENDING` |
| `GOTO_STEP` (target=N) | → `SUCCESS` | **STEP N** → `PENDING`, **사이 STEP은 `SKIPPED`** |
| `CLOSE` | → `SUCCESS` | 다음 STEP 열지 않음(종료) |
| `CALL` / `OPEN_CCTV` / `NONE` | 변화 없음 | 변화 없음 |

- **지나친 중간 STEP은 `SKIPPED`로 마킹**한다(LOCKED였던 것만). 예: `GOTO_STEP target:3`을
  STEP 1에서 실행하면 STEP 1→`SUCCESS`, **STEP 2→`SKIPPED`**, STEP 3→`PENDING`.
- 나중에 그 STEP으로 다시 `GOTO`하면 `SKIPPED`→`PENDING`으로 재활성된다.
- 이미 `SUCCESS`인 STEP은 재완료/회귀하지 않는다(단조).
- (구분) 개별 `COMPLETE_ACTION`의 완료 토글은 STEP 상태가 아니라 컴포넌트 스코프의
  `CompletionState`(`PENDING`/`DONE`)를 쓴다.

---

## 5. 스키마 정의

표기: ✔=필수, 공란=선택. 기본값은 "기본" 열.

### 5.1 컨테이너 / 서브객체

**Template (루트)**
| 필드 | 타입 | 필수 | 기본 | 설명 |
|---|---|---|---|---|
| `templateId` | string | ✔ | | 식별자 |
| `eventName` | string | ✔ | | 표시명 |
| `theme` | ThemeKey | ✔ | `DEFAULT` | 색 팔레트 |
| `version` | int | | 1 | 스키마 버전 |
| `steps` | Step[] | ✔ | | STEP 목록 |

**Step**
| 필드 | 타입 | 필수 | 기본 | 설명 |
|---|---|---|---|---|
| `no` | int | ✔ | | STEP 번호 |
| `title` | string | ✔ | | 제목 |
| `state` | StepState | | `LOCKED` | 생애주기: `LOCKED`/`PENDING`/`SUCCESS` (§4.6) |
| `complete` | CompleteSpec | | null | 헤더 완료 버튼(있을 때만 렌더) |
| `components` | Component[] | ✔ | | 본문 |

**CompleteSpec**: `{ "action": ActionKind = "MARK_COMPLETE" }`
> `complete`에는 **상태를 두지 않는다.** 완료 여부는 `step.state === "SUCCESS"`로 판정한다.
> 헤더 완료버튼 클릭 = `complete.action` 실행 → 해당 STEP `SUCCESS` + 다음 STEP `PENDING`.

**Action**
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `kind` | ActionKind | ✔ | 동작 종류 |
| `target` | int | GOTO_STEP 시 | 이동할 `step.no` |
| `payload` | object | | kind별 부가값 |

**Condition (`showWhen`)**
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `kind` | ConditionKind | ✔ | 조건 종류 |
| `prevAction` | string | PREV_ACTION 시 | 이전 옵션 label/id |
| `stepNo` | int | STEP_STATE 시 | 대상 STEP |
| `stepState` | StepState | STEP_STATE 시 | 기대 상태 |

**공통 컴포넌트 속성 (모든 componentType)**
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `componentType` | ComponentType | ✔ | 종류 |
| `id` | string | | 참조/추적용 |
| `showWhen` | Condition | | 노출 조건(없으면 항상) |

### 5.2 컴포넌트 타입별 속성

**LABEL**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | ✔ | |
| `emphasis` | Emphasis | | `BODY` |

**BUTTON_GROUP**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `layout` | `{ direction: LayoutDirection, gap: int }` | | `{ ROW, 2 }` |
| `options` | ButtonOption[] | ✔ | (1~N) |

*ButtonOption*
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `label` | string | ✔ | |
| `variant` | Variant | ✔ | |
| `size` | Size | | `MD` |
| `icon` | string(이모지/기호) | | 없음 |
| `action` | Action | ✔ | |
| `state` | CompletionState | | (선택 상태 표시) |

**PHONE_CONTACT**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `orgName` | string | ✔ | |
| `phone` | string | ✔ | |
| `prefix` | string | | 리스트 마커(예: "--") |
| `icon` | string(이모지/기호) | | `"☎"` |
| `action` | Action | | `{ kind: CALL, payload:{ number: phone } }` |

**COMPLETE_ACTION**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | ✔ | |
| `emphasis` | Emphasis | | `BODY` |
| `state` | CompletionState | | `PENDING` |
| `action` | Action | | 완료 시 부수효과(예: BROADCAST) |

**CONDITIONAL_NOTE**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | ✔ | |
| `showWhen` | Condition | ✔ | |
| `emphasis` | Emphasis | | `CAPTION` |

**MEDIA_REF**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | | |
| `source` | MediaSource | ✔ | |
| `refId` | string | | 대상 식별자 |
| `action` | Action | | `{ kind: OPEN_CCTV }` |

---

## 6. 예시 JSON (화재감지 — STEP 01~04)

```json
{
  "templateId": "fire-detection",
  "eventName": "화재감지",
  "theme": "FIRE",
  "version": 1,
  "steps": [
    {
      "no": 1,
      "title": "화재 감지 인식(오작동 확인)",
      "state": "PENDING",
      "complete": { "action": "MARK_COMPLETE" },
      "components": [
        { "componentType": "LABEL", "emphasis": "BODY",    "text": "화재 신호 위치 확인" },
        { "componentType": "LABEL", "emphasis": "CAPTION", "text": "CCTV 화면 및 현장 상태 확인" },
        { "componentType": "BUTTON_GROUP",
          "layout": { "direction": "ROW", "gap": 2 },
          "options": [
            { "label": "화재발생",   "variant": "SUCCESS", "size": "MD", "icon": ">",
              "action": { "kind": "GOTO_STEP", "target": 2 } },
            { "label": "비상상황",   "variant": "DANGER",  "size": "MD", "icon": ">",
              "action": { "kind": "GOTO_STEP", "target": 2 } },
            { "label": "오작동확인", "variant": "INFO",    "size": "MD", "icon": ">",
              "action": { "kind": "CLOSE" } }
          ]
        }
      ]
    },
    {
      "no": 2,
      "title": "화재 상황전파 (실제 화재 시)",
      "state": "LOCKED",
      "components": [
        { "componentType": "COMPLETE_ACTION", "emphasis": "BODY",
          "text": "비상대피 방송 송출 (텔레폰페이징)",
          "state": "PENDING",
          "action": { "kind": "BROADCAST" } },
        { "componentType": "PHONE_CONTACT", "orgName": "통합관제센터",
          "phone": "000-0000-0000", "icon": "☎",
          "action": { "kind": "CALL", "payload": { "number": "000-0000-0000" } } }
      ]
    },
    {
      "no": 3,
      "title": "화재 현장 출동 및 신고",
      "state": "LOCKED",
      "components": [
        { "componentType": "LABEL", "emphasis": "BODY", "text": "초등 조치 확인" },
        { "componentType": "BUTTON_GROUP",
          "layout": { "direction": "ROW", "gap": 2 },
          "options": [
            { "label": "화재진압 완료", "variant": "SUCCESS", "size": "MD", "icon": ">",
              "action": { "kind": "MARK_COMPLETE" } },
            { "label": "화재진압 불가", "variant": "DANGER",  "size": "MD", "icon": ">",
              "action": { "kind": "GOTO_STEP", "target": 4 } }
          ]
        },
        { "componentType": "COMPLETE_ACTION", "emphasis": "BODY",
          "text": "비상대피 방송 송출 (텔레폰페이징)",
          "state": "PENDING",
          "action": { "kind": "BROADCAST" } },
        { "componentType": "CONDITIONAL_NOTE",
          "text": "( 화재진압 불가 및 중상자 발생 시 )",
          "emphasis": "CAPTION",
          "showWhen": { "kind": "PREV_ACTION", "prevAction": "화재진압 불가" } },
        { "componentType": "PHONE_CONTACT", "orgName": "소방서",
          "phone": "000-000-0000", "prefix": "--", "icon": "☎",
          "showWhen": { "kind": "PREV_ACTION", "prevAction": "화재진압 불가" },
          "action": { "kind": "CALL", "payload": { "number": "000-000-0000" } } }
      ]
    },
    {
      "no": 4,
      "title": "상황처리",
      "state": "LOCKED",
      "components": [
        { "componentType": "COMPLETE_ACTION", "emphasis": "BODY",
          "text": "상황종료 방송 송출",
          "state": "PENDING",
          "action": { "kind": "BROADCAST" } }
      ]
    }
  ]
}
```

---

## 7. 미리보기 (HTML)

위 JSON을 붙여넣으면 Unity SOP 패널이 어떻게 렌더되는지 확인하는 미리보기 화면을 함께
제공한다.

- 파일: **`docs/architecture/sop-template-preview.html`**
- 사용법: 파일을 브라우저로 열기(더블클릭) → 좌측에 JSON 입력 → 우측에 실시간 렌더.
- 외부 의존성 없음(단일 파일, 오프라인 동작). 색/간격은 §4 토큰을 그대로 매핑.
- 성격: §3의 "WYSIWYG 미리보기" 개념 검증용 목업. 실제 Unity 렌더와 픽셀 100% 동일은
  아니며, 동일 토큰 사전을 공유한다는 전제하의 근사치.

---

## 8. 다음 단계

1. `ThemeKey`별 실제 토큰 팔레트(hex/간격/폰트) 확정 — Unity 팀과 역추출.
2. 서버 도메인/저장 방식(엔티티 vs JSON 컬럼) + `/api/sop/*` 엔드포인트 설계.
3. 이벤트 타입 ↔ 템플릿 바인딩 설계.
4. Web 저작 UI(폼 + WYSIWYG) 구현.
5. 저장 시 스키마 검증(알 수 없는 enum/참조 차단).
