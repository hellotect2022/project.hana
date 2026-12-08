# 동적 SOP 템플릿 설계 — Server-Driven UI (SDUI)

- 작성일: 2026-07-23
- 상태: 설계 논의(초안). 구현 미착수.
- 관련: Unity SOP 패널(화재감지 등), Web 관리자 SOP 저작 화면, 이벤트 도메인(추후 이벤트↔템플릿 바인딩)

---

## 1. 배경 / 문제

SOP(표준운영절차) 패널은 Unity 3D 관제 화면 우측에 뜬다(예: "화재감지" 이벤트 →
STEP 01~04 절차 표시). 이 절차를 **Web 관리자 화면에서 동적으로 저작·편집**하고,
**Unity가 그 정의를 읽어 렌더**하려 한다.

초기 아이디어는 "Web에서 Unity UXML을 만들어 넘긴다"였으나 아래 이유로 기각한다.

### UXML 교환 포맷 기각 사유
1. **UXML은 레이아웃(껍데기)만 표현.** SOP의 핵심인 동작/로직(버튼→분기, 완료토글,
   조건부 STEP, 전화/방송 액션)은 UXML이 아니라 Unity C#에 있다. UXML만 넘겨선
   동적 SOP의 알맹이를 전달할 수 없다.
2. **강결합.** Web이 Unity 커스텀 엘리먼트/USS 클래스/레이아웃을 전부 알아야 하고,
   Unity UI가 바뀌면 Web 편집기도 깨진다.
3. **검증 불가 / 런타임 크래시.** 깨진 UXML은 Unity를 죽인다. Web이 Unity 스키마
   적합성을 신뢰성 있게 검증할 수 없다.

---

## 2. 채택 방향 — Server-Driven UI (SDUI)

**Web은 "SOP 의미 모델(JSON)"만 저작하고, Unity가 그것을 자기 UI 컴포넌트로 렌더한다.**

| 주체 | 담당 | 표현하는 것 |
|---|---|---|
| **Web (에디터)** | SOP 의미 모델(JSON) 저작 | 구조·콘텐츠·로직: STEP, 컴포넌트, 액션·분기 |
| **Unity (렌더러)** | JSON → UI 렌더 | 컴포넌트 타입별 UXML 템플릿 매핑. **룩앤필 소유** |

- Web = "뭘 보여주고 어떻게 동작하는가"(데이터)
- Unity = "어떻게 생겼나"(픽셀) — 단, 아래 디자인 토큰 계약으로 **결정적**으로 고정
- 새 SOP는 JSON만 바꾸면 됨 → Unity 재빌드 불필요(진짜 동적)

---

## 3. 디자인 통제권 스펙트럼

"Web이 픽셀 디자인까지 통제할 수 있나?"에 대한 답. **raw 픽셀은 던지지 않는다.**
대신 **디자인 토큰**으로 통제권을 가져온다.

| 레벨 | Web이 던지는 것 | Unity 자유도 | 결과 |
|---|---|---|---|
| L0 순수 의미 | "버튼그룹 3개" | 높음 | 디자인 여러 개(애매) |
| **L1 의미+토큰** ⭐ | 의미 + variant/size/emphasis/순서 | 0(결정적) | 디자인 1개 |
| L2 레이아웃 계약 | + 컬럼/그룹/간격토큰/노출조건 | 0 | 디자인 1개 |
| L3 raw 픽셀 | 좌표·px·hex·폰트 | 0 | UXML 강결합 재현(함정) |

- "정보를 던졌더니 Unity에서 디자인이 여러 개 나올 것 같다"는 **L0(계약이 느슨)** 문제.
  해결책은 픽셀 전송이 아니라 **계약을 조여(L1) 애매함 제거** → Unity 출력이 하나로 결정.
- **채택: L1(필요 시 부분적으로 L2).**

### 왜 raw 픽셀(L3)은 함정인가
- Unity/Web은 레이아웃 엔진·DPI·폰트·세이프에어리어가 달라 절대 px가 1:1로 안 맞음.
- 디자인 변경 시마다 데이터 마이그레이션(강결합 부활).
- 잘못된 좌표 = 런타임 크래시.

### Web이 디자인 권한을 갖는 두 장치
- **A. 공유 디자인 토큰 계약**: Web·Unity가 동일 토큰 사전(색/간격/타이포/variant)을
  구현. Web은 토큰을 고르고, Unity는 토큰→픽셀 매핑을 **유일하게** 갖는다. 같은 토큰 →
  같은 픽셀 = 결정성.
- **B. WYSIWYG 미리보기**: Web 에디터가 같은 토큰 규칙으로 미리보기 렌더(HTML/CSS).
  Unity 결과와 시각적으로 일치 → 저작자가 "보이는 대로" 편집.

> 디자인 결정권 = Web(토큰 선택) / 픽셀 매핑 = Unity(단 하나의 해석) / 검증 = WYSIWYG.

---

## 4. 그룹핑 Taxonomy (핵심)

SOP는 화재만이 아니다(침수·정전·보안·설비고장 등). 상황마다 다른 디자인이 필요하다.
"어떤 디자인으로 어떻게 만들어라"를 **사전 지정**하려면 항목을 4개 축으로 그룹핑한다.

### 축 1. 구조(Structure) — 계층 컨테이너
```
Template(상황: 화재/침수/…)
 └ Step(STEP 01, 02, …)         ← 헤더(번호+제목)+완료액션(선택)+본문
    └ Component(본문 블록들)      ← 아래 "축 2" 타입들
```

### 축 2. 컴포넌트 타입(Component Type) — 본문 빌딩블록 (스크린샷 역추출)
| 타입 | 화면 예시 | 주요 속성 |
|---|---|---|
| `label` / 지시문 | "화재 신호 위치 확인", "초등 조치 확인" | text, emphasis(제목/보조) |
| `button-group` | 화재발생 / 비상상황 / 오작동확인 | options[]{label, variant, action} |
| `phone-contact` | 통합관제센터 ☎ 000-0000-0000 | orgName, phone, icon, action=CALL |
| `complete-action` | 각 STEP 우측 "완료" 버튼 | state(pending/done), action=MARK_COMPLETE |
| `conditional-note` | "( 화재진압 불가 및 중상자 발생 시 )" | text, showWhen(조건) |
| `media-ref`(후보) | "CCTV 화면 및 현장 상태 확인" | source(cctv), 참조 |
| `broadcast-action`(후보) | 비상대피 방송 송출(텔레폰페이징) | action=BROADCAST |

→ **고정 세트로 못 박는다.** 새 생김새가 필요하면 raw 픽셀이 아니라 **새 타입을 등록**
(Unity+Web 공동 정의)해서 흡수.

### 축 3. 표현 토큰(Presentation Token) — 색/크기/타이포
| 토큰군 | 값(예) | 화면 근거 |
|---|---|---|
| `variant`(의미색) | `danger`(빨강), `warn`, `success/primary`(teal), `info`(파랑), `neutral`(회색) | 화재발생=teal, 비상상황=빨강, 오작동=파랑, 완료(비활성)=회색 |
| `size` | `sm` `md` `lg` | 버튼 높이 |
| `emphasis` | `title` `body` `caption` | STEP 제목 vs 보조 지시문 |
| `stepHeaderStyle` | navy 바 + 번호 배지 | STEP 01 헤더 |
| `icon` | phone/chevron(`>`)/bell 등 | 전화 아이콘, 버튼 우측 `>` |
| `spacing` | 스케일 1~8(px 아님) | STEP/컴포넌트 간격 |

### 축 4. 상태 & 동작(State & Behavior)
| 그룹 | 값 |
|---|---|
| 상태(State) | `pending`/`done`(완료토글), `enabled`/`disabled`, 조건부 `visible` |
| 동작(Action) | `GOTO_STEP`(분기), `CALL`(전화), `BROADCAST`(방송), `MARK_COMPLETE`, `CLOSE`, `OPEN_CCTV` |

> 요약: **구조(계층) × 컴포넌트타입(고정세트) × 표현토큰 × 상태·동작** 4축으로 그룹핑.
> Web은 이 4축의 값을 조합만 하고, Unity는 각 조합을 **하나의 결정적 렌더**로 매핑.

---

## 5. 상황별 다양성 해결 — "테마 프리셋"

상황마다 컴포넌트를 새로 만드는 게 아니라, **동일 컴포넌트 타입 위에 테마(색 팔레트/
아이콘 세트)를 갈아끼운다.**

- `Theme` = 상황 카테고리별 프리셋: 예) `fire`(레드/오렌지 강조), `flood`(블루),
  `power`(옐로), `security`(퍼플).
- Template은 `theme` 하나를 참조 → Step/Component는 variant만 쓰면 테마가 실제 색으로 해석.
- 결과: 상황이 100개여도 컴포넌트 타입은 그대로, **테마 + 컴포넌트 배치**만 다름 → 확장적.

---

## 6. JSON 스키마(개념 예시)

```json
{
  "templateId": "fire-detection",
  "title": "화재감지",
  "theme": "fire",
  "steps": [
    {
      "no": 1,
      "title": "화재 감지 인식(오작동 확인)",
      "complete": { "action": "MARK_COMPLETE", "state": "pending" },
      "components": [
        { "type": "label", "emphasis": "body", "text": "화재 신호 위치 확인" },
        { "type": "label", "emphasis": "caption", "text": "CCTV 화면 및 현장 상태 확인" },
        { "type": "button-group", "layout": { "direction": "row", "gap": 2 },
          "options": [
            { "label": "화재발생",   "variant": "success", "size": "md", "icon": "chevron",
              "action": { "kind": "GOTO_STEP", "target": 2 } },
            { "label": "비상상황",   "variant": "danger",  "size": "md", "icon": "chevron",
              "action": { "kind": "GOTO_STEP", "target": 2 } },
            { "label": "오작동확인", "variant": "info",    "size": "md", "icon": "chevron",
              "action": { "kind": "CLOSE" } }
          ]}
      ]
    },
    {
      "no": 3,
      "title": "화재 현장 출동 및 신고",
      "components": [
        { "type": "label", "emphasis": "body", "text": "초등 조치 확인" },
        { "type": "button-group",
          "options": [
            { "label": "화재진압 완료", "variant": "success", "action": { "kind": "MARK_COMPLETE" } },
            { "label": "화재진압 불가", "variant": "danger",  "action": { "kind": "GOTO_STEP", "target": 4 } }
          ]},
        { "type": "conditional-note",
          "text": "( 화재진압 불가 및 중상자 발생 시 )",
          "showWhen": { "prevAction": "화재진압 불가" } },
        { "type": "phone-contact", "orgName": "소방서", "phone": "000-000-0000",
          "action": { "kind": "CALL" } }
      ]
    }
  ]
}
```

---

## 7. 남은 결정사항 / 다음 단계

1. **디자인 토큰 사전의 소유·정의** — Unity 팀이 이미 가진 패널 색/간격/버튼 스타일을
   **토큰으로 역추출**해 Web과 공유하는 것이 출발점.
2. **컴포넌트 타입 고정 세트 확정** — §4 축2 목록을 최종 확정(후보 항목 포함 여부).
3. **동작(Action) 종류 범위** — 분기/전화/방송/CCTV 외 필요한 액션 정의.
4. **이벤트 ↔ 템플릿 바인딩** — 이벤트 타입(화재감지 등)이 어떤 템플릿을 띄우는지 매핑 축.
   (별도 설계 — 이 문서는 템플릿 저작에 한정)
5. **Web WYSIWYG 미리보기** — 토큰 사전 확정 후 렌더 프리뷰 구현.
6. **버전/검증** — 스키마 버저닝 + 저장 시 유효성 검증(잘못된 참조/액션 차단).

> 이 문서는 "UXML 기각 → SDUI 채택 → L1 토큰 통제 → 4축 그룹핑 + 테마 프리셋"까지의
> 설계 합의를 기록한다. 구현 전 §7 항목을 순서대로 확정한다.

---

## 8. 화면 전체 JSON 예시 (화재감지, STEP 01~04)

실제 Unity SOP 패널(화재감지) 화면을 §4 규칙으로 그대로 직렬화한 결과.

```json
{
  "templateId": "fire-detection",
  "eventName": "화재감지",
  "theme": "fire",
  "steps": [
    {
      "no": 1,
      "title": "화재 감지 인식(오작동 확인)",
      "state": "active",
      "complete": { "action": "MARK_COMPLETE", "state": "pending" },
      "components": [
        { "type": "label", "emphasis": "body",    "text": "화재 신호 위치 확인" },
        { "type": "label", "emphasis": "caption", "text": "CCTV 화면 및 현장 상태 확인" },
        { "type": "button-group",
          "layout": { "direction": "row", "gap": 2 },
          "options": [
            { "label": "화재발생",   "variant": "success", "size": "md", "icon": "chevron",
              "action": { "kind": "GOTO_STEP", "target": 2 } },
            { "label": "비상상황",   "variant": "danger",  "size": "md", "icon": "chevron",
              "action": { "kind": "GOTO_STEP", "target": 2 } },
            { "label": "오작동확인", "variant": "info",    "size": "md", "icon": "chevron",
              "action": { "kind": "CLOSE" } }
          ]
        }
      ]
    },
    {
      "no": 2,
      "title": "화재 상황전파 (실제 화재 시)",
      "state": "active",
      "components": [
        { "type": "complete-action", "emphasis": "body",
          "text": "비상대피 방송 송출 (텔레폰페이징)",
          "state": "pending",
          "action": { "kind": "BROADCAST" } },
        { "type": "phone-contact", "orgName": "통합관제센터",
          "phone": "000-0000-0000", "icon": "phone",
          "action": { "kind": "CALL" } }
      ]
    },
    {
      "no": 3,
      "title": "화재 현장 출동 및 신고",
      "state": "active",
      "components": [
        { "type": "label", "emphasis": "body", "text": "초등 조치 확인" },
        { "type": "button-group",
          "options": [
            { "label": "화재진압 완료", "variant": "success", "size": "md", "icon": "chevron",
              "action": { "kind": "MARK_COMPLETE" } },
            { "label": "화재진압 불가", "variant": "danger",  "size": "md", "icon": "chevron",
              "action": { "kind": "GOTO_STEP", "target": 4 } }
          ]
        },
        { "type": "complete-action", "emphasis": "body",
          "text": "비상대피 방송 송출 (텔레폰페이징)",
          "state": "done",
          "action": { "kind": "BROADCAST" } },
        { "type": "conditional-note",
          "text": "( 화재진압 불가 및 중상자 발생 시 )",
          "showWhen": { "prevAction": "화재진압 불가" } },
        { "type": "phone-contact", "orgName": "소방서",
          "phone": "000-000-0000", "icon": "phone", "prefix": "--",
          "action": { "kind": "CALL" } }
      ]
    },
    {
      "no": 4,
      "title": "상황처리",
      "state": "locked",
      "components": [
        { "type": "complete-action", "emphasis": "body",
          "text": "상황종료 방송 송출",
          "state": "pending",
          "action": { "kind": "BROADCAST" } }
      ]
    }
  ]
}
```

### 매핑 포인트(화면 ↔ JSON)
- STEP 01 완료 = **헤더 레벨**(`step.complete`). STEP 02/03/04의 "…방송 송출 …완료" =
  **행 레벨**(`complete-action`). 화면상 버튼 위치가 실제로 다름.
- STEP 03 방송송출은 흰 활성버튼 → `state: "done"`. 나머지 회색 → `pending`.
- STEP 04는 흐리게(dim) → `state: "locked"`.
- 색은 전부 **의미 토큰(variant)**: teal=`success`, 빨강=`danger`, 파랑=`info`. 실제 hex는
  `theme: "fire"`가 해석(§5, §9).

---

## 9. 축 정의의 저장·관리 — ENUM vs 레지스트리

§4의 4축 정의를 시스템 어디에 두고 관리할지. **전부 서버 ENUM은 안 된다.** 축마다
성격이 달라 두 갈래로 나눈다.

### 판단 기준
> **닫힌 집합 + 코드가 분기 + 거의 안 변함 → ENUM**
> **확장 집합 + 코드 분기 안 함 + 자주 변함(디자이너) → DB/설정 레지스트리**

| 항목 | 성격 | 저장 위치 |
|---|---|---|
| `ComponentType`(label/button-group/phone…) | 코드 switch 분기, 유한, 거의 불변 | **Java ENUM** |
| `ActionKind`(GOTO_STEP/CALL/BROADCAST/CLOSE/MARK_COMPLETE/OPEN_CCTV) | 서버·Unity 분기, 유한 | **Java ENUM** |
| `Variant`(danger/success/info/neutral) | 의미색, 유한 | **Java ENUM** |
| `Size`·`Emphasis`·`StepState` | 유한, 코드 분기 | **Java ENUM** |
| `Theme` 팔레트(fire=이 빨강, flood=이 파랑…) | 자주 추가/변경, 코드 분기 안 함 | **DB 테이블 / 버전드 JSON 매니페스트** |
| 토큰→픽셀 매핑(md=42px, gap2=8px…) | 디자인 튜닝 대상 | **DB / 매니페스트** |
| 컴포넌트별 허용 속성 스키마(검증용) | 확장 | **레지스트리(코드 or DB)** |

### 왜 Theme는 ENUM이면 안 되나
Theme를 enum으로 박으면 "침수 테마 추가"가 **코드 수정 + 재배포**가 된다. SDUI의 목적
(재배포 없이 동적)이 깨진다. 그래서 Theme·토큰값은 **데이터**로 관리.

### 3곳(Web·Server·Unity) 공유가 핵심
1. **닫힌 ENUM** → 서버가 권위(Java enum). 단, 하드코딩 방치 말고 **`GET /api/sop/meta`**
   로 목록 노출 → Web/Unity가 fetch해 동기화(enum 추가 시 세 곳 안 틀어짐).
2. **Theme/토큰 매니페스트** → DB 테이블 or 버전드 JSON, **`GET /api/sop/design-tokens`**
   로 서빙 → Web WYSIWYG·Unity 렌더러가 동일 소스 소비(= 디자인 결정성).
3. **저장 시 컴포넌트 스키마 검증** → 잘못된 type/action/참조 차단.

> 한 줄: 분기하는 닫힌 집합만 ENUM(+메타 API로 공유), 디자인 값(테마·토큰)은
> DB/매니페스트로 데이터화. 이래야 "새 상황·새 색"이 재배포 없이 추가된다.

---

## 10. 축 사전 정의 카탈로그 (ENUM + 컴포넌트 속성 스키마)

§4의 4축을 실제 값·속성 수준까지 못 박은 카탈로그. **JSON 필드명 = 대응 ENUM 이름**으로
맞춰, JSON만 봐도 어떤 축의 값인지 구분되게 한다.

### 10.1 명명 규칙 (JSON 필드 ↔ ENUM)

| JSON 필드 | 대응 ENUM | 위치 |
|---|---|---|
| `componentType` | `ComponentType` | 모든 컴포넌트 (§8의 `type`을 `componentType`으로 정식화) |
| `action.kind` | `ActionKind` | Action 객체 |
| `variant` | `Variant` | 버튼/옵션 |
| `size` | `Size` | 버튼/옵션 |
| `emphasis` | `Emphasis` | 텍스트 계열 |
| `state` | `CompletionState` | 완료 토글/옵션 |
| `step.state` | `StepState` | Step |
| `icon` | `IconName` | 버튼/전화 |
| `layout.direction` | `LayoutDirection` | button-group |
| `showWhen.kind` | `ConditionKind` | 조건부 노출 |
| `source` | `MediaSource` | media-ref |
| `theme` | `ThemeKey`(데이터) | Template |

> 규칙: 필드값이 닫힌 집합이면 필드명을 그 ENUM 이름의 camelCase로 둔다.

### 10.2 ENUM 카탈로그 (닫힌 집합 — Java ENUM)

**`ComponentType`** — 본문 빌딩블록 종류
| 값 | 의미 |
|---|---|
| `LABEL` | 지시문/설명 텍스트 |
| `BUTTON_GROUP` | 선택 버튼 묶음(분기/액션) |
| `PHONE_CONTACT` | 기관명 + 전화번호 + 다이얼 |
| `COMPLETE_ACTION` | 작업행 + 완료 토글 버튼 |
| `CONDITIONAL_NOTE` | 조건부 안내 문구 |
| `MEDIA_REF` | CCTV 등 미디어 참조(후보) |

**`ActionKind`** — 상호작용 시 수행 동작
| 값 | 의미 | 부가 payload |
|---|---|---|
| `GOTO_STEP` | 특정 STEP으로 분기 | `target`(step.no) |
| `CALL` | 전화 다이얼 | `number` |
| `BROADCAST` | 방송/텔레폰페이징 송출 | `channel`(opt) |
| `MARK_COMPLETE` | 완료 처리(토글) | — |
| `OPEN_CCTV` | CCTV 화면 열기 | `cctvId`(opt) |
| `CLOSE` | 패널/절차 종료 | — |
| `NONE` | 동작 없음(표시 전용) | — |

**`Variant`** — 의미색(테마가 실제 hex로 해석)
| 값 | 의미 | 화면 예 |
|---|---|---|
| `PRIMARY` | 기본 강조 | — |
| `SUCCESS` | 정상/진행(teal) | 화재발생, 화재진압 완료 |
| `DANGER` | 위험/경보(red) | 비상상황, 화재진압 불가 |
| `WARN` | 주의 | — |
| `INFO` | 정보(파랑) | 오작동확인 |
| `NEUTRAL` | 비활성/보조(회색) | 완료(pending) 버튼 |

**`Size`**: `SM` · `MD` · `LG` (기본 `MD`)
**`Emphasis`**: `TITLE` · `BODY` · `CAPTION` (텍스트 위계)
**`StepState`**: `ACTIVE`(진행) · `LOCKED`(잠금/흐림) · `DONE`(완료)
**`CompletionState`**: `PENDING`(미완료) · `DONE`(완료)
**`LayoutDirection`**: `ROW` · `COLUMN` (기본 `ROW`)
**`ConditionKind`**: `ALWAYS` · `PREV_ACTION`(이전 선택 결과) · `STEP_STATE`(특정 STEP 상태)
**`MediaSource`**: `CCTV` (확장 예정)
**`IconName`**: `CHEVRON`(`>`) · `PHONE` · `BELL` · `NONE`
> `IconName`·`MediaSource`는 준개방 집합 — 자주 늘면 ENUM 대신 §9의 레지스트리로 이관 검토.

**`ThemeKey`** (ENUM 아님 — DB/매니페스트 데이터): `DEFAULT` · `FIRE` · `FLOOD` · `POWER` · `SECURITY` …

### 10.3 공통 구조 (컨테이너 & 서브객체)

**Template (루트)**
| 필드 | 타입 | 필수 | 기본 | 설명 |
|---|---|---|---|---|
| `templateId` | string | ✔ | | 템플릿 식별자 |
| `eventName` | string | ✔ | | 표시명(예: 화재감지) |
| `theme` | ThemeKey | ✔ | `DEFAULT` | 색 팔레트 프리셋 |
| `version` | int | | 1 | 스키마 버전 |
| `steps` | Step[] | ✔ | | STEP 목록 |

**Step**
| 필드 | 타입 | 필수 | 기본 | 설명 |
|---|---|---|---|---|
| `no` | int | ✔ | | STEP 번호 |
| `title` | string | ✔ | | STEP 제목 |
| `state` | StepState | | `ACTIVE` | 진행/잠금/완료 |
| `complete` | CompleteSpec | | null | 헤더 레벨 완료 버튼(STEP 01 형) |
| `components` | Component[] | ✔ | | 본문 컴포넌트 |

**CompleteSpec**: `{ action: ActionKind=MARK_COMPLETE, state: CompletionState=PENDING }`

**Action (객체)**
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `kind` | ActionKind | ✔ | 동작 종류 |
| `target` | int | GOTO_STEP 시 | 이동할 step.no |
| `payload` | object | opt | kind별 부가값(number/channel/cctvId 등) |

**Condition (`showWhen`)**
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `kind` | ConditionKind | ✔ | ALWAYS/PREV_ACTION/STEP_STATE |
| `prevAction` | string | PREV_ACTION 시 | 이전 옵션 label 또는 id |
| `stepNo` | int | STEP_STATE 시 | 대상 STEP |
| `stepState` | StepState | STEP_STATE 시 | 기대 상태 |

**공통 컴포넌트 속성(모든 componentType)**
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `componentType` | ComponentType | ✔ | 컴포넌트 종류 |
| `id` | string | | 참조/추적용(선택) |
| `showWhen` | Condition | | 노출 조건(없으면 항상) |

### 10.4 컴포넌트 타입별 속성 스키마

**`LABEL`**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | ✔ | |
| `emphasis` | Emphasis | | `BODY` |

**`BUTTON_GROUP`**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `layout` | `{ direction: LayoutDirection, gap: int(토큰) }` | | `{ROW, 2}` |
| `options` | ButtonOption[] | ✔ | (1~N) |

*ButtonOption*
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `label` | string | ✔ | |
| `variant` | Variant | ✔ | |
| `size` | Size | | `MD` |
| `icon` | IconName | | `NONE` |
| `action` | Action | ✔ | |
| `state` | CompletionState | | 선택 상태 표시(opt) |

**`PHONE_CONTACT`**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `orgName` | string | ✔ | |
| `phone` | string | ✔ | |
| `prefix` | string | | 리스트 마커(예: "--") |
| `icon` | IconName | | `PHONE` |
| `action` | Action | | `{kind: CALL, payload:{number: phone}}` |

**`COMPLETE_ACTION`** (작업행 + 완료 토글)
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | ✔ | |
| `emphasis` | Emphasis | | `BODY` |
| `state` | CompletionState | | `PENDING` |
| `action` | Action | | 완료 시 부수효과(예: BROADCAST). 없으면 순수 체크 |

**`CONDITIONAL_NOTE`**
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | ✔ | |
| `showWhen` | Condition | ✔ | |
| `emphasis` | Emphasis | | `CAPTION` |

**`MEDIA_REF`** (후보)
| 필드 | 타입 | 필수 | 기본 |
|---|---|---|---|
| `text` | string | | |
| `source` | MediaSource | ✔ | |
| `refId` | string | | 대상 식별자(예: cctvId) |
| `action` | Action | | `{kind: OPEN_CCTV}` |

### 10.5 카탈로그 요약

- **컴포넌트 타입**: 6종(LABEL, BUTTON_GROUP, PHONE_CONTACT, COMPLETE_ACTION,
  CONDITIONAL_NOTE, MEDIA_REF).
- **ENUM(닫힌 집합)**: `ComponentType`, `ActionKind`, `Variant`, `Size`, `Emphasis`,
  `StepState`, `CompletionState`, `LayoutDirection`, `ConditionKind`, `MediaSource`,
  `IconName` — 서버 Java enum + `GET /api/sop/meta` 노출(§9).
- **데이터(레지스트리)**: `ThemeKey`/토큰 팔레트 — `GET /api/sop/design-tokens`(§9).
- **§8 JSON의 `type` → `componentType`** 으로 정식화(다음 예시부터 적용).
