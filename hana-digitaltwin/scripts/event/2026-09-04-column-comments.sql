-- 이벤트 도메인 테이블/컬럼 주석 — 엔티티의 @Comment 와 동일 내용을 실제 DB 에 반영
--
-- 왜 별도 SQL 인가
--   Hibernate 의 @Comment 는 **DDL 을 생성할 때만** 반영된다(CREATE TABLE / ADD COLUMN).
--   이 테이블들은 마이그레이션 SQL 로 만들었고 ddl-auto=update 는 기존 컬럼에 코멘트를
--   소급 추가하지 않으므로, DB 주석은 이 스크립트로 넣어야 한다.
--
-- 실행 시점: 재구조화 SQL 이후 아무 때나(멱등, 반복 실행 안전)
-- 확인:  \d+ core.tbl_event   또는 아래 조회 쿼리 참고

BEGIN;

-- ═════════════════════════════════════════════════════════════
-- tbl_event_rule — [설정] 무엇을 감시하고 걸리면 어떤 채널을 켤지
-- ═════════════════════════════════════════════════════════════
COMMENT ON TABLE core.tbl_event_rule IS
    '이벤트 규칙 — 감시 대상·조건·출력 채널 설정(3계층 중 ''설정'')';

COMMENT ON COLUMN core.tbl_event_rule.rule_id IS
    '규칙 PK. 발생 이벤트(tbl_event.rule_id)가 소프트 참조로 이 값을 박제한다';
COMMENT ON COLUMN core.tbl_event_rule.rule_name IS
    '규칙명. 발생 시 tbl_event.rule_name 으로 복사되어, 나중에 규칙명을 바꿔도 과거 이벤트 표시는 그대로 유지된다';
COMMENT ON COLUMN core.tbl_event_rule.description IS
    '규칙 설명(운영 메모). 평가에 쓰이지 않는다';
COMMENT ON COLUMN core.tbl_event_rule.scope IS
    '적용 범위. CATEGORY=category_id 하위 장비 전체 / DEVICE=device_id 단일 장비';
COMMENT ON COLUMN core.tbl_event_rule.category_id IS
    'scope=CATEGORY 일 때 대상 카테고리(소프트 참조). 대/중/소 어느 깊이든 가능하며 평가 시 하위 소분류로 전개된다';
COMMENT ON COLUMN core.tbl_event_rule.device_id IS
    'scope=DEVICE 일 때 대상 장비(소프트 참조). 이 규칙이 같은 태그의 카테고리 규칙을 override 한다';
COMMENT ON COLUMN core.tbl_event_rule.tag_name IS
    '감시 대상 포인트의 태그명. 이 값이 비면 어떤 포인트와도 매칭되지 않아 규칙이 무시된다';
COMMENT ON COLUMN core.tbl_event_rule.point_type IS
    '포인트 타입 방어값(AI/DI 등). 값이 있고 실제 포인트 타입과 다르면 그 포인트는 평가에서 제외한다';
COMMENT ON COLUMN core.tbl_event_rule.condition_kind IS
    '조건 종류. THRESHOLD=아날로그 임계치 비교(operator+level별 threshold) / TOGGLE=디지털 상태값 일치(trigger_value)';
COMMENT ON COLUMN core.tbl_event_rule.operator IS
    'THRESHOLD 비교 연산자(GTE/LTE/GT/LT). TOGGLE 이면 사용하지 않는다';
COMMENT ON COLUMN core.tbl_event_rule.trigger_value IS
    'TOGGLE 트리거값. 포인트 값을 on/off 로 정규화해 이 값과 일치하면 조건 성립. THRESHOLD 면 사용하지 않는다';
COMMENT ON COLUMN core.tbl_event_rule.sustain_sec IS
    '지속 시간(초). 조건이 이 시간만큼 계속 성립해야 발생시킨다. 0=즉시. 인메모리 계측이라 재기동 시 초기화';
COMMENT ON COLUMN core.tbl_event_rule.cooldown_sec IS
    '(미사용) 구 재발생 억제 시간. Active 축이 중복을 구조적으로 막아 불필요해졌다';
COMMENT ON COLUMN core.tbl_event_rule.deadband IS
    '해소 판정 여유값. 발생 임계는 그대로, 해소 임계만 완화해 플래핑을 막는다(GTE/GT는 -, LTE/LT는 +). null=0';
COMMENT ON COLUMN core.tbl_event_rule.suppress_mode IS
    '해소 후 재발생 억제 범위. WHILE_ACTIVE=성립 중에만(기본) / UNTIL_ACKED=사람이 확인할 때까지';
COMMENT ON COLUMN core.tbl_event_rule.active IS
    '규칙 사용 여부. false 면 event-server 가 평가 인덱스에 아예 싣지 않는다(최대 30초 내 반영)';

-- ═════════════════════════════════════════════════════════════
-- tbl_event_rule_level — [설정] 등급별 임계값과 켤 채널
-- ═════════════════════════════════════════════════════════════
COMMENT ON TABLE core.tbl_event_rule_level IS
    '이벤트 규칙의 심각도 등급 — 등급별 임계값과 켤 출력 채널';

COMMENT ON COLUMN core.tbl_event_rule_level.level_id IS
    '등급 PK';
COMMENT ON COLUMN core.tbl_event_rule_level.rule_id IS
    '소속 규칙(tbl_event_rule). 진짜 FK 이며 ON DELETE CASCADE — 규칙을 지우면 등급도 함께 사라진다';
COMMENT ON COLUMN core.tbl_event_rule_level.level IS
    '심각도 등급. CAUTION(주의) < WARNING(경계) < CRITICAL(심각). 여러 등급이 성립하면 최고 심각도를 채택한다';
COMMENT ON COLUMN core.tbl_event_rule_level.threshold_value IS
    '이 등급의 임계값(THRESHOLD 조건 전용). 규칙의 operator 로 포인트 값과 비교한다. TOGGLE 이면 null';
COMMENT ON COLUMN core.tbl_event_rule_level.icon IS
    '이 등급에서 표시할 아이콘 키(클라이언트 렌더용). 평가에 쓰이지 않는다';
COMMENT ON COLUMN core.tbl_event_rule_level.effect IS
    '이 등급에서 재생할 3D 이펙트(NONE/BLINK/COLOR_CHANGE/PULSE). 클라이언트 렌더용';
COMMENT ON COLUMN core.tbl_event_rule_level.display_order IS
    '화면 정렬 순서. 심각도 판정과는 무관하다(판정은 level 값으로 한다)';
COMMENT ON COLUMN core.tbl_event_rule_level.outputs IS
    '이 등급 발생 시 켤 출력 채널 세트(popup/sop/cctv/sms/email/deviceControl). 발생 시 tbl_event.outputs 로 스냅샷 복사되고, 켜진 채널 수만큼 tbl_event_action 행이 생긴다';

-- ═════════════════════════════════════════════════════════════
-- tbl_event — [발생] 실제로 일어난 한 건 + 상태 2축
-- ═════════════════════════════════════════════════════════════
COMMENT ON TABLE core.tbl_event IS
    '이벤트 발생 이력 — 규칙에 걸려 실제로 일어난 한 건(3계층 중 ''발생''). 상태는 active(시스템)/acked_at(사람) 2축이며 서로 독립';

COMMENT ON COLUMN core.tbl_event.event_id IS
    '이벤트 PK(UUIDv7). 발생 시점에 서버가 생성하며 웹소켓 식별자와 같은 값이라 INSERT 응답을 기다리지 않고 발행할 수 있다';
COMMENT ON COLUMN core.tbl_event.legacy_alarm_id IS
    '이관 전 tbl_alarm_history.alarm_id (대조용, 신규 발생은 NULL)';
COMMENT ON COLUMN core.tbl_event.rule_id IS
    '발생시킨 규칙 id(소프트 참조). 규칙이 지워져도 이력은 남는다';
COMMENT ON COLUMN core.tbl_event.rule_name IS
    '발생 시점의 규칙명 스냅샷. 나중에 규칙명을 바꿔도 과거 이벤트 표시는 그대로다';
COMMENT ON COLUMN core.tbl_event.level IS
    '발생 심각도(CAUTION/WARNING/CRITICAL). 여러 등급이 성립했을 때 채택된 최고 심각도';
COMMENT ON COLUMN core.tbl_event.scope IS
    '규칙 적용 범위 스냅샷(CATEGORY/DEVICE)';
COMMENT ON COLUMN core.tbl_event.device_id IS
    '발생 장비 id(소프트 참조). CCTV 조립·화면 이동의 기준';
COMMENT ON COLUMN core.tbl_event.device_key IS
    '발생 장비 식별 키 스냅샷(외부 연동용 문자열)';
COMMENT ON COLUMN core.tbl_event.point_id IS
    '발생 포인트 id(소프트 참조). 활성 유니크 인덱스의 구성 요소이며 NULL 이면 DB 중복 차단이 걸리지 않는다';
COMMENT ON COLUMN core.tbl_event.tag_name IS
    '발생 포인트 태그명 스냅샷';
COMMENT ON COLUMN core.tbl_event.point_type IS
    '포인트 타입 스냅샷(AI/DI 등)';
COMMENT ON COLUMN core.tbl_event.condition_kind IS
    '판정 방식 스냅샷(THRESHOLD/TOGGLE)';
COMMENT ON COLUMN core.tbl_event.value_raw IS
    '발생 순간의 포인트 원시값. ''왜 떴는지''의 근거';
COMMENT ON COLUMN core.tbl_event.threshold_value IS
    '채택된 등급의 임계값 스냅샷(THRESHOLD 전용). value_raw 와 함께 보면 판정 근거가 완성된다';
COMMENT ON COLUMN core.tbl_event.operator IS
    '비교 연산자 스냅샷(GTE/LTE/GT/LT)';
COMMENT ON COLUMN core.tbl_event.trigger_value IS
    'TOGGLE 트리거값 스냅샷';
COMMENT ON COLUMN core.tbl_event.outputs IS
    '발생 레벨의 출력 채널 세트 스냅샷. 켜진 채널 수만큼 tbl_event_action 행이 생기고, 조립 API 가 이 값으로 SOP/CCTV 표출을 결정한다';
COMMENT ON COLUMN core.tbl_event.icon IS
    '발생 등급의 아이콘 키 스냅샷(클라이언트 렌더용)';
COMMENT ON COLUMN core.tbl_event.effect IS
    '발생 등급의 3D 이펙트 스냅샷(클라이언트 렌더용)';
COMMENT ON COLUMN core.tbl_event.occurred_at IS
    '발생 시각. 목록 정렬과 2개월 보관 정책의 기준';
COMMENT ON COLUMN core.tbl_event.active IS
    '[Active 축·시스템] 조건이 지금도 성립 중인가. UNIQUE(rule_id,device_id,point_id) WHERE active 로 같은 규칙+포인트의 활성 건은 1개만 존재한다(중복 발생 차단). 활성 건은 보관 기간이 지나도 삭제하지 않는다';
COMMENT ON COLUMN core.tbl_event.cleared_at IS
    '[Active 축] 정상 복귀(해소) 시각. null 이면 아직 해소되지 않았다. 해소 시 웹소켓으로 EVENT_CLEAR 가 나간다';
COMMENT ON COLUMN core.tbl_event.cleared_value IS
    '[Active 축] 해소 시점의 포인트 값. deadband 를 넘어 정상 범위로 돌아온 값이 기록된다';
COMMENT ON COLUMN core.tbl_event.acked_at IS
    '[Ack 축·사람] 운전원 확인 시각. active 와 독립이라 해소 여부와 무관하게 기록된다. 최초 확인만 남고 재호출은 무시';
COMMENT ON COLUMN core.tbl_event.acked_by IS
    '[Ack 축] 확인한 사용자 id(tbl_user.user_id 소프트 참조)';

-- ═════════════════════════════════════════════════════════════
-- tbl_event_action — [발행] 채널별 액션 로그
-- ═════════════════════════════════════════════════════════════
COMMENT ON TABLE core.tbl_event_action IS
    '이벤트 채널별 액션 로그 — 한 이벤트에서 발행된 채널마다 1행(3계층 중 ''발행''). event_id 는 보관 정책 자유도를 위해 FK 없는 소프트 참조';

COMMENT ON COLUMN core.tbl_event_action.action_id IS
    '액션 PK(UUIDv7). 발행 시점에 event-server 가 생성한다';
COMMENT ON COLUMN core.tbl_event_action.event_id IS
    '소속 이벤트 id(tbl_event.event_id). 보관 정책의 자유도를 위해 FK 를 걸지 않은 소프트 참조';
COMMENT ON COLUMN core.tbl_event_action.channel IS
    '발행 채널(POPUP/SOP/CCTV/SMS/EMAIL/DEVICE_CONTROL). event_id 와 묶여 유니크 — 재발행은 새 행이 아니라 이 행의 status 갱신이다';
COMMENT ON COLUMN core.tbl_event_action.status IS
    '채널별 진행 상태. 클라이언트 채널(POPUP/SOP/CCTV)은 SENT 로 시작해 완료 보고 시 DONE, 서버 채널(SMS/EMAIL/DEVICE_CONTROL)은 발송기 미구현이라 PENDING 으로 남는다';
COMMENT ON COLUMN core.tbl_event_action.payload IS
    '발행 내용(채널마다 형태가 다름). SOP={templateId}, CCTV={source,limit}, SMS/EMAIL={recipientGroupId,templateId}, DEVICE_CONTROL={commandPointId,value}. POPUP 은 이벤트 본문만으로 표출 가능해 비어 있다';
COMMENT ON COLUMN core.tbl_event_action.result IS
    '완료 보고 내용. 클라이언트가 완료 API 에 실어 보낸 body 를 그대로 보관한다(SOP 단계별 응답 등)';
COMMENT ON COLUMN core.tbl_event_action.issued_at IS
    '발행 시각. 이벤트 발생과 동시에 기록된다';
COMMENT ON COLUMN core.tbl_event_action.completed_at IS
    '완료 시각. null 이면 아직 처리되지 않았다(팝업 미확인, SOP 진행중 등)';
COMMENT ON COLUMN core.tbl_event_action.completed_by IS
    '완료 처리한 사용자 id(tbl_user.user_id 소프트 참조). 서버 발송 채널은 null';
COMMENT ON COLUMN core.tbl_event_action.error_message IS
    '실패 사유(status=FAILED 일 때). 외부 전송 오류 등';

COMMIT;

-- ═════════════════════════════════════════════════════════════
-- 확인 쿼리 — 컬럼별 주석 조회
-- ═════════════════════════════════════════════════════════════
--   SELECT c.relname AS table_name, a.attname AS column_name,
--          col_description(c.oid, a.attnum) AS comment
--     FROM pg_class c
--     JOIN pg_namespace n ON n.oid = c.relnamespace
--     JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
--    WHERE n.nspname = 'core'
--      AND c.relname IN ('tbl_event','tbl_event_action','tbl_event_rule','tbl_event_rule_level')
--    ORDER BY c.relname, a.attnum;
