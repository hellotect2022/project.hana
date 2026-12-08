-- =====================================================================
-- hana-hqs-building 02 : 이력 테이블 하이퍼테이블 전환 (TimescaleDB) — 01 직후, 테이블이 비어 있을 때 1회 실행
-- 확장이 설치돼 있을 때만 수행한다. 없으면 아무것도 하지 않고 통과
--   → 일반 테이블 + 보존 잡 DELETE 로 동작한다.
-- 확장 함수의 스키마가 환경마다 다를 수 있어 pg_extension 에서 찾아 호출한다.
-- 테이블은 01 직후라 비어 있으므로 migrate_data 불필요. if_not_exists 로 재실행 안전.
-- =====================================================================
DO $$
DECLARE
    ext_schema text;
BEGIN
    SELECT n.nspname INTO ext_schema
      FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace
     WHERE e.extname = 'timescaledb';

    IF ext_schema IS NULL THEN
        RAISE NOTICE 'timescaledb 확장 없음 — 하이퍼테이블 전환 생략';
        RETURN;
    END IF;

    EXECUTE format('SELECT %I.create_hypertable(%L, %L, chunk_time_interval => interval %L, if_not_exists => true)',
                   ext_schema, 'hqs_building.tbl_seat_usage_snapshot', 'snapshot_at', '7 days');
    EXECUTE format('SELECT %I.create_hypertable(%L, %L, chunk_time_interval => interval %L, if_not_exists => true)',
                   ext_schema, 'hqs_building.tbl_usage_floor_snapshot', 'snapshot_at', '30 days');
    EXECUTE format('SELECT %I.create_hypertable(%L, %L, chunk_time_interval => interval %L, if_not_exists => true)',
                   ext_schema, 'hqs_building.tbl_congestion_measure', 'measured_at', '7 days');
END
$$;
