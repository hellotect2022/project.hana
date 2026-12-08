-- ============================================================================
-- 2026-10-12  누적 전력량 5분 스냅샷 — 금일·금월 전력량 계산의 기준값
--
--   금일 = 현재값 − 오늘 00:00 스냅샷,  금월 = 현재값 − 이달 1일 00:00 스냅샷  (KST)
--   대상 = 카테고리 스키마(schema_definition) 에서 "accumulate": true 인 태그의 포인트
--   기록 = event 서버 EnergySnapshotScheduler 가 5분 정각마다 tbl_device_current_value 의 현재값을 복사
--   값   = 배율(schema "scale") 이 이미 적용된 값 — event 서버가 Kafka 수신 직후 배율을 적용해 모든 저장소에 같은 값이 들어간다
--
-- 포인트 단위 값 이력(전체 10만 포인트)과 분리한 이유: 00:00 정각 기준값이 반드시 있어야 하고, 이력 보존 정책과 무관하게
-- 영구 보관한다(수백 포인트 × 5분 = 1년 수 GB 이하).
--
-- ⚠ event 서버 배포 **전** 실행(스케줄러가 이 테이블에 INSERT). TimescaleDB 확장이 있어야 한다(값 이력이 이미 하이퍼테이블).
-- 대상  PostgreSQL hdt / schema core   (접속정보: 05-08.hanadream_db/docs/db-connections.md)
-- ============================================================================

CREATE TABLE IF NOT EXISTS core.tbl_energy_snapshot (
    bucket_at  timestamptz       NOT NULL,   -- 5분 정각(00:00, 00:05 …)
    point_id   bigint            NOT NULL,   -- 누적 포인트(tbl_device_point.point_id, 소프트 참조)
    device_id  bigint,                       -- 조회 편의
    value      double precision  NOT NULL,   -- 그 시각의 누적값(배율 적용 후)
    source_at  timestamptz,                  -- 현재값이 실제로 갱신된 시각. bucket_at 보다 한참 이전이면 통신 끊김으로 묵은 값
    CONSTRAINT pk_energy_snapshot PRIMARY KEY (point_id, bucket_at)
);

COMMENT ON TABLE  core.tbl_energy_snapshot            IS '누적 전력량 5분 스냅샷(금일·금월 기준값). 2026-10-12';
COMMENT ON COLUMN core.tbl_energy_snapshot.bucket_at  IS '5분 정각 시각(KST 기준 정렬). 같은 시각 중복 INSERT 는 PK 로 무시';
COMMENT ON COLUMN core.tbl_energy_snapshot.value      IS '누적값(스키마 scale 적용 후). 계량기 교체로 줄어들 수 있어 계산은 양수 증가분 합으로 한다';
COMMENT ON COLUMN core.tbl_energy_snapshot.source_at  IS '현재값 갱신 시각(updateDatetime). 오래되면 통신 끊김으로 값이 멈춘 것';

-- TimescaleDB 하이퍼테이블(7일 청크). 이미 하이퍼테이블이면 무시
SELECT create_hypertable('core.tbl_energy_snapshot', 'bucket_at',
                         chunk_time_interval => INTERVAL '7 days', if_not_exists => TRUE);

-- 확인
SELECT hypertable_name FROM timescaledb_information.hypertables WHERE hypertable_name = 'tbl_energy_snapshot';
-- → 1행

-- 누적 대상 포인트 미리보기 — 카테고리 관리 화면에서 태그에 "누적" 을 켠 뒤 돌려 보면 스냅샷 대상이 보인다
-- SELECT p.point_id, d.device_id, d.device_name, p.tag_name, s->>'scale' AS scale
--   FROM core.tbl_device_point p
--   JOIN core.tbl_device d ON d.device_id = p.device_id
--   JOIN core.tbl_device_category c ON c.category_id = d.category_id
--   CROSS JOIN LATERAL jsonb_array_elements(c.schema_definition) s
--  WHERE s->>'tagName' = p.tag_name AND COALESCE((s->>'accumulate')::boolean, false);
