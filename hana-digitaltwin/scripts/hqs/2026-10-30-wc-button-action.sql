-- =====================================================================
-- 화장실 물리버튼 조치 현황 (2026-10-30)
--
-- HQS 가 버튼 눌림에 대한 조치 결과(조치현황·조치일시·관계사·부서·조치자)를
-- POST /api/v1/hqs/wcButtonAction 으로 보내 주면 장비당 1행으로 덮어쓴다(이력 없음).
-- HQS 는 device_name 으로 보내고, API 가 device_id 로 바꿔 저장한다.
-- 통합 SI 에는 core2.vw_hanadream_01 에 LEFT JOIN 으로 붙여 제공한다(뷰 DDL 은 별도).
-- =====================================================================

CREATE TABLE IF NOT EXISTS core.tbl_hqs_wc_button_action (
    device_id       bigint       PRIMARY KEY REFERENCES core.tbl_device(device_id),
    device_name     varchar(255) NOT NULL,
    action_status   varchar(32)  NOT NULL,
    action_at       timestamptz,
    action_company  varchar(100),
    action_dept     varchar(100),
    action_user     varchar(100),
    last_payload    jsonb,
    updated_at      timestamptz  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  core.tbl_hqs_wc_button_action                IS '화장실 물리버튼 조치 현황 — HQS 수신, 장비당 1행 덮어쓰기(이력 없음)';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.device_id      IS '버튼 장비 (HQS 가 보낸 device_name 으로 찾은 값)';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.device_name    IS 'HQS 가 보낸 장비명 원문(수신 당시 값)';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.action_status  IS '조치현황 — HQS 값 그대로(예: 조치대기, 진행완료)';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.action_at      IS '조치일시(HQS actionAt). 조치대기면 NULL';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.action_company IS '조치관계사';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.action_dept    IS '조치부서';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.action_user    IS '조치자';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.last_payload   IS 'HQS 가 마지막으로 보낸 요청 본문 원문(확인용)';
COMMENT ON COLUMN core.tbl_hqs_wc_button_action.updated_at     IS '마지막 수신 시각';

-- 확인
-- SELECT * FROM core.tbl_hqs_wc_button_action ORDER BY updated_at DESC;
