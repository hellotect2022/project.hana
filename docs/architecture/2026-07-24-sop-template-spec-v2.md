# SOP 동적 템플릿 스펙 v2 (SDUI) — 회의 반영본

- 작성일: 2026-07-24
- 상태: 스펙 v2 (기획·디자인·클라이언트 회의 합의 반영). v1을 대체.
- 이전본: `2026-07-23-sop-template-spec.md` (v1) — **이 문서로 대체(superseded)**
- 결정 근거/배경: `2026-07-23-sop-dynamic-template-sdui.md` (UXML 기각→SDUI, 통제권, ENUM/레지스트리)

---

## 0. v1 → v2 변경 요약

| 항목 | v1 | v2 (이번 합의) |
|---|---|---|
| 콘텐츠 컴포넌트 수 | 6종 | **5종** (`MEDIA_REF` 삭제, `CONDITIONAL_NOTE`→`NOTE`) |
| **STEP 헤더** | Step **컨테이너**의 속성(암묵) | **`STEP` 컴포넌트로 승격** — 평탄한 컴포넌트 스트림에서 구간 구분 |
| 구조 | `Template > Step{items[]}` | **`Template > components[]`(평탄)** — `STEP`이 섹션 시작 |
| 텍스트 크기 | `Emphasis` + `Size` | **제거 — 전부 고정 동일 크기** |
| 그룹핑 | 없음 | **Group 컨테이너(테두리 표식, 시각적 묶음)** |
| StepState | (Step에) LOCKED/PENDING/SUCCESS/SKIPPED | **`STEP` 컴포넌트의 `state`** 로 이동 (값·규칙 유지) |
| **theme** | `ThemeKey` (상황별 색 프리셋) | **삭제 — Variant를 단일 고정 팔레트로 해석** |
| ActionKind / Variant | — | 유지 |
| **icon** | 컴포넌트 필드 | **삭제 — 아이콘은 클라이언트(Unity)가 자체 처리** |

---

## 1. 한 줄 개념 (불변)

> Web은 **"SOP 의미 모델(JSON)"** 만 만들고, Unity는 그 JSON을 자기 UI로 **렌더**한다.
> 디자인은 픽셀이 아니라 **의미 토큰(variant)** 으로 통제 → Unity 출력이 결정적.

---

## 2. 기본 규칙 (통일 규약)

| # | 규칙 | 예 |
|---|---|---|
| R1 | 필드명 = 대응 ENUM의 camelCase | `componentType`, `action.kind` |
| R2 | 닫힌 집합 값 = ENUM 상수(UPPER_SNAKE) | `"LABEL"`, `"STEP"`, `"DANGER"` |
| R3 | `action`(부수효과)은 `{ kind, payload? }`. 흐름은 `STEP.rules` | `{ "kind":"CALL", "payload":{"number":"..."} }` |
| R5 | 색은 의미 토큰(`variant`)로만. 실제 hex는 **단일 고정 팔레트**가 해석 | `"variant":"DANGER"` (hex 금지) |
| R6 | **텍스트/버튼 크기는 고정** — 크기 지정 필드 없음 | (Size/Emphasis 삭제) |
| R7 | 텍스트(`text`/`title`/`label`/`orgName`)는 자유 문자열 | `"화재 신호 위치 확인"` |
| R9 | 알 수 없는 `componentType`/`kind`는 저장 시 검증에서 거부 | — |
| R10 | GROUP·FRAME 은 **컨테이너 컴포넌트**(componentType) — 자식 `components[]` | `{ "componentType":"GROUP", "components":[…] }` (§5.3) |
| R11 | root 키는 `steps`. 각 STEP이 자식 `components[]`를 품는다(중첩) | (§3) |

---

## 3. 계층 구조 (중첩 트리 — STEP은 자식을 품는 컨테이너 컴포넌트)

```
Template
 └─ steps[]                                   ← STEP 목록 (root 키 = steps)
     └─ STEP (componentType:"STEP")           ← 헤더(no/title/state/complete?) + 자식 품음
         └─ components[]                      ← 콘텐츠(5종 leaf) / GROUP(논리) / FRAME(박스)
             ├─ Component (5종 leaf)           ← action?
             ├─ GROUP     (논리 그룹, 테두리 없음) ← { componentType:"GROUP", components[] }
             └─ FRAME     (테두리 박스 컴포넌트)   ← { componentType:"FRAME", components[] }
```

- **STEP은 `componentType`를 가진 컴포넌트**이면서 자기 `components[]`(자식)를 품는 **컨테이너**다.
- root 배열 키는 **`steps`**(STEP 목록). STEP의 자식 배열은 **`components`**(leaf 5종/group).
- STEP의 `state`(생애주기)가 자식의 활성/비활성을 지배.
- **STEP만 최상위 고정**. group/FRAME는 서로 **중첩 허용**(leaf + group + FRAME 재귀). 단 어디든 **STEP 중첩은 불가**.

---

## 4. ENUM 카탈로그 (닫힌 집합 = Server Java enum)

### 4.1 ComponentType — 8종 (STEP·GROUP·FRAME 컨테이너 + 콘텐츠 5)
| 값 | 분류 | 의미 | 이미지 대응 |
|---|---|---|---|
| `STEP` | **컨테이너** | 헤더(네이비 바) + 자식 `components[]` 품음 | "STEP 03 · 화재 현장 출동 및 신고" |
| `LABEL` | 콘텐츠 | 지시문/설명 텍스트(⊙ 마커) | "⊙ 화재 신호 위치 확인" |
| `COMPLETE_ACTION` | 콘텐츠 | 작업행 + 완료 토글 버튼 | "⊙ … [완료]" |
| `BUTTON_GROUP` | 콘텐츠 | 선택 버튼 묶음(분기·액션) | 화재발생/비상상황/오작동확인 |
| `PHONE_CONTACT` | 콘텐츠 | 기관명 + 전화번호 + 다이얼 | "-- 소방서 : ☎ 00-0000-0000" |
| `NOTE` | 콘텐츠 | 안내/주석 문구 | "(※ 화재진압 불가 및 중상자 발생 시)" |
| `GROUP` | **컨테이너** | **논리 그룹**(테두리 없음)으로 자식 묶음(Unity 자간) | 묶인 영역 |
| `FRAME` | **컨테이너** | **테두리 박스**로 자식 감쌈(시각) | 박스로 묶인 영역 |

> **STEP도 `componentType`** 이지만 **컨테이너**(자식 `components[]` 보유). root 키는 `steps`이고
> 그 원소는 전부 STEP, 콘텐츠 5종은 STEP의 자식(`components`)으로 들어간다(§5).

### 4.2 ActionKind (부수효과 전용 — 흐름은 STEP.rules)
| 값 | 의미 | payload |
|---|---|---|
| `CALL` | 전화 다이얼 | `number` |
| `BROADCAST` | 방송/텔레폰페이징 송출 | `channel?` |
| `MARK_COMPLETE` | 완료 처리(토글) | — |
| `NONE` | 동작 없음(표시 전용) | — |

> **`GOTO_STEP`·`CLOSE` 제거**: 흐름 제어(다음 STEP/종료)는 컴포넌트 `action`이 아니라
> **`STEP.rules`(전이 규칙, §4.6)** 가 담당. `action`은 부수효과(전화/방송)만.

### 4.3 Variant — 의미색 (**단일 고정 팔레트**가 hex로 해석)
`PRIMARY` · `SUCCESS`(teal) · `DANGER`(red) · `WARN` · `INFO`(blue) · `NEUTRAL`(gray)
> theme 삭제로 상황별 색 스와핑은 없다. Variant→hex 매핑은 **하나의 고정 디자인 토큰**
> (Unity/디자인 시스템 소유, `GET /api/sop/design-tokens` 또는 상수).

### 4.4 그 외 ENUM
| ENUM | 값 | 기본 |
|---|---|---|
| `StepState` (생애주기, Step) | `LOCKED` `PENDING` `SUCCESS` `SKIPPED` | `LOCKED` |
| `CompletionState` (개별 완료토글) | `PENDING` `DONE` | `PENDING` |

> **삭제된 ENUM/필드: `Size`, `Emphasis`, `MediaSource`, `IconName`, `ThemeKey`/`theme`,
> `LayoutDirection`/`layout`, `ConditionKind`/`showWhen`(조건부 노출 제거 — 모든 컴포넌트 항상 표시).**
> 응답 직렬화는 `@JsonInclude(NON_NULL)` — 값 없는 필드는 키가 아예 오지 않는다.

### 4.5 Step 생애주기(`Step.state`) + 게이팅 규칙
| 값 | 의미 | 표시 |
|---|---|---|
| `LOCKED` | 아직 진입 전 | 헤더/본문 흐림 + 🔒 |
| `PENDING` | 활성·미완료(현재 진행) | 헤더 주황 강조 |
| `SUCCESS` | 완료 | 배지 초록 ✓ |
| `SKIPPED` | 전이로 지나쳐 건너뜀 | 회색 ⤼ + "건너뜀" |

**게이팅(핵심) — "체크(check) → 전부 체크되면 STEP.rules로 전이"**
- STEP이 `PENDING`이면 **하위 항목 전부 활성**(비활성화 없음).
- **필수(체크 대상) = `COMPLETE_ACTION` + `BUTTON_GROUP`**. LABEL/NOTE/PHONE_CONTACT는 아님.
  - `COMPLETE_ACTION`: 완료 클릭 시 checked. `BUTTON_GROUP`: 옵션 선택 시 checked(+선택 버튼 `id` 기록).
- **필수 전부 checked → `STEP.rules` 평가로 전이.**
- `check`·선택 id 는 런타임(인스턴스) 상태 — 템플릿 body 저장 안 함.

### 4.6 STEP.rules — 전이 규칙 (흐름 결정)
버튼은 흐름을 갖지 않고(선택만), **STEP이 전이를 결정**한다. 전이 규칙은 **STEP 최상위 `rules`** 로 둔다(래퍼 `next` 없음, `default` 없음).
```json
"rules": [ { "when": ["complete", "false_alarm"], "next": 4 } ]
```
> **래퍼 `next`/`default` 제거**: 규칙 배열을 STEP 바로 아래 `rules` 로 둔다. "규칙 미매칭"의 기본 동작은 **순번상 다음 STEP** 이므로 별도 `default` 불필요.
> **`goto` → `next`**: 규칙의 이동 대상 키(클라이언트 Unity C# 에서 `goto`가 예약어라 회피).
> **`when` 은 id 배열(AND)**: 나열된 id(COMPLETE_ACTION 완료 · BUTTON_GROUP 옵션 선택)가 **전부 충족**돼야 그 규칙이 매칭.
> **규칙에 `next` 없으면 SOP 종료**(terminate). 즉 옛 `"CLOSE"` 대신 **`next` 생략 = 종료**.

| 평가(필수 전부 checked 순간) | 결과 |
|---|---|
| `rules` 중 `when`(id 배열)이 **모두 충족**된 첫 매칭 + `next` 있음 | 그 `next`(STEP no)로 |
| 첫 매칭인데 `next` **없음** | **SOP 종료** |
| 매칭 없음 | **순번상 다음 STEP** (없으면 종료) |
| 앞으로 점프 시 사이 STEP | `SKIPPED` |

- **충족 id 집합** = 체크된 `COMPLETE_ACTION` id ∪ 선택된 `BUTTON_GROUP` 옵션 id.
- 규칙 `next`(대상)는 존재하는 STEP 번호(정수/문자열). 규칙 `when`의 각 id 는 그 STEP 의 **참조가능 id(COMPLETE_ACTION·BUTTON_GROUP 옵션)** 에 존재해야 함(검증). **스텝 내 참조가능 id 는 유일**(중복 시 저장 거부).
- **모든 STEP 은 `rules` 필수**(전이를 명시 — 저장 시 검증). 종료 STEP 은 `next` 없는 규칙 1개로 종료를 명시. (순번 폴백은 안전망일 뿐, 전이는 rules 로 결정.)

- 종료(규칙 `next` 생략)는 즉시 SOP 완료 처리.
- 지나친 중간 STEP은 `SKIPPED`(LOCKED였던 것만). `SUCCESS`는 재완료/회귀 없음.
- `LOCKED`(미도달) vs `SKIPPED`(지나침)은 화면상 둘 다 잠금이나 이력상 구분 저장.

---

## 5. 스키마 정의

표기: ✔=필수, 공란=선택.

### 5.1 컨테이너 / 서브객체

**Template (루트)**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `templateId` | string | ✔ | |
| `eventName` | string | ✔ | |
| `version` | int | | 2 |
| `steps` | STEP[] | ✔ | STEP 목록 (root 키 = steps) |

**STEP (컨테이너 컴포넌트 — `componentType:"STEP"`)**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `componentType` | `"STEP"` | ✔ | |
| `no` | int | ✔ | STEP 번호(배지) |
| `title` | string | ✔ | 제목 |
| `state` | StepState | | `LOCKED` |
| `complete` | `{ action: ActionKind }` | | null (헤더 "완료" 버튼) |
| `rules` | NextRule[] | ✔ | 전이 규칙(§4.6). **모든 STEP 필수**(종료 STEP 은 `next` 없는 규칙 1개) |
| `components` | (Component \| Group \| FRAME)[] | ✔ | 자식 콘텐츠/그룹/프레임 |

**NextRule**: `{ "when": ["<id>", ...], "next"?: <STEP no> }` — `when`=충족 id 배열(AND, COMPLETE_ACTION·BUTTON_GROUP 옵션 id). `next` 있으면 그 STEP 으로, **`next` 생략 = SOP 종료**. (래퍼 `next`/`default` 없음 — 미매칭 시 순번상 다음.)

> `complete`에 상태를 두지 않는다. 완료 여부는 `STEP.state === "SUCCESS"`로 판정.

**Action**(부수효과): `{ kind: ActionKind(✔), payload?: object }`

**공통 컴포넌트 속성 (모든 leaf 콘텐츠)**
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `componentType` | ComponentType | ✔ | 종류 |
| `id` | string | | 참조/추적 |

### 5.2 콘텐츠 컴포넌트 5종 (STEP의 `components[]` 자식)

> STEP(컨테이너)은 §5.1에 정의. 아래 5종은 STEP의 자식으로만 들어간다.

**LABEL** — `{ text: string(✔) }` · 렌더 시 ⊙ 마커 자동 접두.

**COMPLETE_ACTION**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | ✔ | |
| `state` | CompletionState | | `PENDING` |
| `action` | Action | | `{ kind: MARK_COMPLETE }` |

**BUTTON_GROUP** (항상 가로 배치 — `layout` 없음)
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `options` | ButtonOption[] | ✔ | (1~N) |

*ButtonOption*: `{ id?: string, label(✔), variant: Variant(✔), action?: Action }`
> - `id`: 로그/결과 + **STEP.rules `rules.when` 라우팅 키**. 전이에 쓰이는 `COMPLETE_ACTION`·`BUTTON_GROUP` 옵션은 `id` 필수(스텝 내 유일).
> - `action`: **선택**(부수효과 CALL/BROADCAST/NONE만). **흐름(다음 STEP)은 버튼이 아니라 STEP.rules**(§4.6).
> - `size` 없음(고정 크기).

**PHONE_CONTACT**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `orgName` | string | ✔ | |
| `phone` | string | ✔ | |
| `prefix` | string | | 리스트 마커(예: "--") |
| `action` | Action | | `{ kind: CALL, payload:{ number: phone } }` |

**NOTE** — `{ text: string(✔) }` · 안내/주석 문구.

**FRAME** (컨테이너 컴포넌트 — `componentType:"FRAME"`) — **테두리 박스**로 자식을 감쌈(시각).
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `componentType` | `"FRAME"` | ✔ | |
| `id` | string | | 식별자(선택) |
| `components` | (Component \| Group \| FRAME)[] | ✔ | leaf/group/FRAME 중첩 허용 (STEP만 불가) |

### 5.3 GROUP (논리 그룹 컨테이너 — 테두리 없음, `componentType:"GROUP"`)

**시각 요소가 아니라 "이 컴포넌트들이 한 그룹"이라는 논리 컨테이너.** Unity가 자간(spacing)을
조정하는 용도. **테두리 박스는 그리지 않는다**(박스가 필요하면 `FRAME` 사용). FRAME 과 동일 구조(componentType + components), 렌더만 다름.

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `componentType` | `"GROUP"` | ✔ | |
| `id` | string | | 그룹 식별자(선택) |
| `label` | string | | 그룹 라벨(선택) |
| `components` | (Component \| GROUP \| FRAME)[] | ✔ | leaf/GROUP/FRAME 중첩 허용 (STEP만 불가) |

- `{ "componentType":"GROUP", "components":[ ...leaf... ] }` 형태.
- 미리보기(웹)에선 자식만 렌더(테두리 없음). 실제 자간 처리는 Unity가 담당.

---

## 6. 예시 JSON (화재감지 — nested steps + 게이팅)

```json
{
  "templateId": "fire-detection",
  "eventName": "화재감지",
  "version": 2,
  "steps": [
    {
      "componentType": "STEP", "no": 1, "title": "화재 감지 인식(오작동 확인)", "state": "PENDING",
      "rules": [ { "when": ["complete", "false_alarm"], "next": 4 } ],
      "components": [
        { "componentType": "COMPLETE_ACTION", "id": "complete", "text": "화재 신호 위치 확인",
          "state": "PENDING", "action": { "kind": "MARK_COMPLETE" } },
        { "componentType": "LABEL", "text": "CCTV 화면 및 현장 상태 확인" },
        { "componentType": "BUTTON_GROUP", "options": [
          { "id": "fire",        "label": "화재발생",   "variant": "SUCCESS" },
          { "id": "emergency",   "label": "비상상황",   "variant": "DANGER" },
          { "id": "false_alarm", "label": "오작동 확인", "variant": "INFO" }
        ]}
      ]
    },
    {
      "componentType": "STEP", "no": 2, "title": "화재 상황전파 (실제 화재 시)", "state": "LOCKED",
      "components": [
        { "componentType": "COMPLETE_ACTION", "text": "비상대피 방송 송출 (텔레폰페이징)",
          "state": "PENDING", "action": { "kind": "BROADCAST" } },
        { "componentType": "PHONE_CONTACT", "orgName": "통합관제센터", "phone": "000-000-0000",
          "action": { "kind": "CALL" } }
      ]
    },
    {
      "componentType": "STEP", "no": 3, "title": "화재 현장 출동 및 신고", "state": "LOCKED",
      "components": [
        { "componentType": "LABEL", "text": "초동 조치 확인" },
        { "componentType": "BUTTON_GROUP", "options": [
          { "id": "suppress_done", "label": "화재진압 완료", "variant": "SUCCESS" },
          { "id": "suppress_fail", "label": "화재진압 불가", "variant": "DANGER" }
        ]},
        { "componentType": "COMPLETE_ACTION", "text": "비상대피 방송 송출 (텔레폰페이징)",
          "state": "PENDING", "action": { "kind": "BROADCAST" } },
        { "componentType": "GROUP", "id": "g-fire-fail",
          "components": [
            { "componentType": "NOTE", "text": "( 화재진압 불가 및 중상자 발생 시 )" },
            { "componentType": "PHONE_CONTACT", "orgName": "소방서", "phone": "000-000-0000",
              "prefix": "--", "action": { "kind": "CALL" } }
          ]
        }
      ]
    },
    {
      "componentType": "STEP", "no": 4, "title": "상황처리", "state": "LOCKED",
      "components": [
        { "componentType": "COMPLETE_ACTION", "text": "상황종료 방송 송출",
          "state": "PENDING", "action": { "kind": "BROADCAST" } }
      ]
    }
  ]
}
```

- root `steps[]`는 전부 STEP이고, 각 STEP이 자기 `components[]`(자식)를 품는다. STEP도 `componentType`.
- STEP 1: `화재 신호 위치 확인`(COMPLETE_ACTION) **완료해야** 버튼(화재발생 등) 활성화(게이팅 A).
- STEP 3 하단 **소방서 ☎ + (※문구)** 는 `group`(논리 그룹 — 테두리 없음, Unity 자간용). 테두리 박스가
  필요하면 `FRAME` 사용.

---

## 7. 미리보기 (HTML)

- 파일: `docs/architecture/sop-template-preview.html` — **v2(B) 반영 완료**
  (root `components[]`의 STEP 컨테이너 + 자식 콘텐츠 5종 + 게이팅 A + Group 박스 + 크기 고정 + theme 제거).
- 좌측에 위 §6 예시 JSON이 로드돼 있고, 우측에서 클릭하면 게이팅(필수완료→버튼활성)·전이가 동작.
- `viewer.html?file=2026-07-24-sop-template-spec-v2.md` 로 이 문서 렌더 확인.

---

## 8. 다음 단계

1. **미리보기 HTML v2 갱신** (평탄 스트림 + STEP 컴포넌트 + 그룹 박스 + 5종 + 크기 고정).
2. **Variant별 고정 팔레트(hex) 확정** — Unity 팀과 역추출(단일 세트, theme 없음).
3. 서버 도메인/저장 방식 + `/api/sop/*` + `GET /api/sop/meta`.
4. 이벤트 타입 ↔ 템플릿 바인딩.
5. Web 저작 UI(폼 + WYSIWYG + **STEP 구간·그룹 묶기 UX**).
6. 저장 시 스키마 검증(알 수 없는 enum/참조/컨테이너 내 STEP 차단. group/FRAME 중첩은 허용).
