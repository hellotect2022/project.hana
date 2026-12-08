-- 제어 포인트 유형화 (TOGGLE / ENUM / RANGE)
-- 배포 전 1회 수동 실행. 실행 순서: 이 SQL → 새 코드 배포.
--
-- 기존 컬럼은 하나도 건드리지 않는다. command_type DEFAULT 'TOGGLE' 이라
-- 이미 등록된 제어 포인트는 변경 없이 그대로 동작한다(백필 불필요).
--
-- 배경: DeviceControlService 가 "1"/"0"/"on"/"off" 만 받아서 퍼센트 제어(pos 0~100)를
--       보낼 수 없었다. 유형을 두고 유형별로 전송값을 검증한다.

BEGIN;

ALTER TABLE core.tbl_device_command_point
    ADD COLUMN IF NOT EXISTS command_type varchar(16) NOT NULL DEFAULT 'TOGGLE',
    ADD COLUMN IF NOT EXISTS on_label     varchar(32),
    ADD COLUMN IF NOT EXISTS off_label    varchar(32),
    ADD COLUMN IF NOT EXISTS min_value    double precision,
    ADD COLUMN IF NOT EXISTS max_value    double precision,
    ADD COLUMN IF NOT EXISTS step_value   double precision,
    ADD COLUMN IF NOT EXISTS unit         varchar(16),
    ADD COLUMN IF NOT EXISTS options      jsonb;

COMMENT ON COLUMN core.tbl_device_command_point.command_type IS
    '제어 유형. TOGGLE=두 값 전환(on_value/off_value) / ENUM=옵션 중 선택(options) / RANGE=숫자 입력(min~max). 유형에 따라 화면 컨트롤과 전송값 검증이 달라진다';
COMMENT ON COLUMN core.tbl_device_command_point.on_value IS
    '[TOGGLE] ON 명령으로 외부에 전송할 값';
COMMENT ON COLUMN core.tbl_device_command_point.off_value IS
    '[TOGGLE] OFF 명령으로 외부에 전송할 값';
COMMENT ON COLUMN core.tbl_device_command_point.on_label IS
    '[TOGGLE] ON 버튼 표시명(예: 올림). 비우면 ON 으로 표시';
COMMENT ON COLUMN core.tbl_device_command_point.off_label IS
    '[TOGGLE] OFF 버튼 표시명(예: 내림). 비우면 OFF 로 표시';
COMMENT ON COLUMN core.tbl_device_command_point.min_value IS
    '[RANGE] 허용 최솟값(포함). 범위 밖 값은 서버가 거부한다';
COMMENT ON COLUMN core.tbl_device_command_point.max_value IS
    '[RANGE] 허용 최댓값(포함)';
COMMENT ON COLUMN core.tbl_device_command_point.step_value IS
    '[RANGE] 입력 단위. 1=정수만, 0.5=반값 허용. 비우면 단위 제약 없음';
COMMENT ON COLUMN core.tbl_device_command_point.unit IS
    '[RANGE] 화면 표시용 단위(%, ℃ 등). 전송값에는 포함되지 않는다';
COMMENT ON COLUMN core.tbl_device_command_point.options IS
    '[ENUM] 선택 가능한 값 목록 [{"value":"1","label":"정지"}]. 옵션 1개면 버튼 1개(순간 명령)로 렌더된다';

COMMIT;

-- ═════════════════════════════════════════════════════════════
-- 검증
-- ═════════════════════════════════════════════════════════════
-- 기존 행이 전부 TOGGLE 로 채워졌는지(회귀 확인의 출발점)
--   SELECT command_type, count(*) FROM core.tbl_device_command_point GROUP BY command_type;
--
-- 컬럼·주석 확인
--   SELECT a.attname, col_description(c.oid, a.attnum) AS comment
--     FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
--     JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
--    WHERE n.nspname='core' AND c.relname='tbl_device_command_point' ORDER BY a.attnum;

-- ═════════════════════════════════════════════════════════════
-- 운영 데이터 예시 — 전동롤스크린 제어(category_id=170)
--   ud   : TOGGLE  올림/내림
--   stop : ENUM    옵션 1개(정지)
--   pos  : RANGE   0~100 %, step 1
-- ※ command_point_id 는 실제 값으로 바꿔 실행할 것
-- ═════════════════════════════════════════════════════════════
--   UPDATE core.tbl_device_command_point
--      SET command_type='TOGGLE', on_label='올림', off_label='내림'
--    WHERE command_point_id = ?;
--
--   UPDATE core.tbl_device_command_point
--      SET command_type='ENUM', options='[{"value":"1","label":"정지"}]'::jsonb
--    WHERE command_point_id = ?;
--
--   UPDATE core.tbl_device_command_point
--      SET command_type='RANGE', min_value=0, max_value=100, step_value=1, unit='%'
--    WHERE command_point_id = ?;

-- ═════════════════════════════════════════════════════════════
-- 롤백
-- ═════════════════════════════════════════════════════════════
--   ALTER TABLE core.tbl_device_command_point
--       DROP COLUMN IF EXISTS command_type, DROP COLUMN IF EXISTS on_label,
--       DROP COLUMN IF EXISTS off_label,    DROP COLUMN IF EXISTS min_value,
--       DROP COLUMN IF EXISTS max_value,    DROP COLUMN IF EXISTS step_value,
--       DROP COLUMN IF EXISTS unit,         DROP COLUMN IF EXISTS options;
