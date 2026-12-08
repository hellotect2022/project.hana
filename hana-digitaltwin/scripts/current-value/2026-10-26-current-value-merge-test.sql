-- =============================================================================
-- 현재값 태그 단위 병합 시험(2026-10-26) — 복사 테이블 생성 / 비교 / 정리
--   event 서버 hdt.current-value.write-mode=SHADOW 일 때
--   실제 tbl_device_current_value 는 기존(통째 교체), 이 복사 테이블은 병합으로 기록된다.
--   실제 테이블은 건드리지 않는다.
-- =============================================================================

-- ─────────────────────────────────────────────────────────────────────────────
-- 1. 생성 + 시작 상태 복사 (SHADOW 로 event 서버를 켜기 직전에 실행. 다시 실행하면 처음부터 다시 비교)
-- ─────────────────────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS core.tbl_device_current_value_merge_test
    (LIKE core.tbl_device_current_value INCLUDING DEFAULTS INCLUDING CONSTRAINTS INCLUDING INDEXES);

TRUNCATE core.tbl_device_current_value_merge_test;
INSERT INTO core.tbl_device_current_value_merge_test
SELECT * FROM core.tbl_device_current_value;

-- 확인: PK(device_id) 가 복사됐는지 (없으면 ON CONFLICT 가 실패한다)
SELECT conname, pg_get_constraintdef(oid)
  FROM pg_constraint
 WHERE conrelid = 'core.tbl_device_current_value_merge_test'::regclass;


-- ─────────────────────────────────────────────────────────────────────────────
-- 2. 비교 — 시험을 얼마간 돌린 뒤 실행
-- ─────────────────────────────────────────────────────────────────────────────

-- 2-1. 요약: 장비 수, points 가 완전히 같은 장비 수, 다른 장비 수
SELECT count(*)                                             AS devices,
       count(*) FILTER (WHERE r.points = m.points)          AS same_points,
       count(*) FILTER (WHERE r.points IS DISTINCT FROM m.points) AS diff_points,
       count(*) FILTER (WHERE r.device_id IS NULL)          AS only_in_merge,
       count(*) FILTER (WHERE m.device_id IS NULL)          AS only_in_replace
  FROM core.tbl_device_current_value r
  FULL JOIN core.tbl_device_current_value_merge_test m USING (device_id);

-- 2-2. 태그 단위 차이 — 병합 쪽에만 남은 태그(= 기존 방식이 지운 태그), 값이 다른 태그
WITH r AS (
    SELECT cv.device_id, cv.device_key, e->>'tagName' AS tag, e->>'valueRaw' AS val, e->>'updateDatetime' AS at
      FROM core.tbl_device_current_value cv, jsonb_array_elements(COALESCE(cv.points, '[]'::jsonb)) e
), m AS (
    SELECT cv.device_id, cv.device_key, e->>'tagName' AS tag, e->>'valueRaw' AS val, e->>'updateDatetime' AS at
      FROM core.tbl_device_current_value_merge_test cv, jsonb_array_elements(COALESCE(cv.points, '[]'::jsonb)) e
)
SELECT COALESCE(m.device_id, r.device_id)   AS device_id,
       COALESCE(m.device_key, r.device_key) AS device_key,
       COALESCE(m.tag, r.tag)               AS tag_name,
       CASE WHEN r.tag IS NULL THEN '병합에만 있음(기존 방식에서 지워짐)'
            WHEN m.tag IS NULL THEN '기존에만 있음'
            ELSE '값/시각 다름' END         AS diff,
       r.val AS replace_value, r.at AS replace_at,
       m.val AS merge_value,   m.at AS merge_at
  FROM r
  FULL JOIN m ON m.device_id = r.device_id AND m.tag IS NOT DISTINCT FROM r.tag
 WHERE r.tag IS NULL OR m.tag IS NULL
    OR r.val IS DISTINCT FROM m.val OR r.at IS DISTINCT FROM m.at
 ORDER BY 1, 3
 LIMIT 500;

-- 2-3. 같은 태그가 한 장비에 두 번 이상 들어간 경우(병합 로직 이상 여부) — 0 건이어야 정상
SELECT cv.device_id, e->>'tagName' AS tag_name, count(*)
  FROM core.tbl_device_current_value_merge_test cv, jsonb_array_elements(COALESCE(cv.points, '[]'::jsonb)) e
 GROUP BY 1, 2
HAVING count(*) > 1
 ORDER BY 3 DESC
 LIMIT 100;


-- ─────────────────────────────────────────────────────────────────────────────
-- 3. 정리 — 시험이 끝나면 (write-mode 를 REPLACE 또는 MERGE 로 바꾼 뒤)
-- ─────────────────────────────────────────────────────────────────────────────
-- DROP TABLE IF EXISTS core.tbl_device_current_value_merge_test;
