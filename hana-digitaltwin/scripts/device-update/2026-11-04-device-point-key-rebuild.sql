-- =====================================================================================
-- device_key / point_key 규칙 점검·재생성 (2026-11-04)
--
--   device_key = {대코드}_{중코드}_{소코드}_{device_name}
--   point_key  = {device_key}_{tag_name}
--
--   규칙 원본: DeviceKeyUtils.buildDeviceKey / buildPointKey
--     - 카테고리 코드 = TRIM(category_code). 비어 있으면 category_name 정리값(공백→_, 허용 외 문자 제거)
--     - device_name·tag_name 은 TRIM
--   장비명이 바뀌었는데 키가 예전 이름으로 남은 행을 찾아 바로잡는다.
--
-- 실행 순서 (DBeaver 등 같은 세션에서 차례로)
--   STEP 0  임시 뷰 생성 (세션이 끊기면 다시 실행)
--   STEP 1  건수 요약
--   STEP 2  어긋난 장비·포인트 목록
--   STEP 3  충돌 점검 — 결과가 0행이어야 STEP 4 진행
--   STEP 4  수정 (트랜잭션) — 검증 후 COMMIT / ROLLBACK
--
-- 건드리지 않는 것
--   tbl_event.device_key, tbl_device_value_history.device_key — 발생 당시 기록이라 그대로 둔다.
--   tbl_device_current_value.updated_at — 값 이력 PERIODIC 판정에 쓰여서 바꾸지 않는다(device_key 만 맞춘다).
-- =====================================================================================


-- ─────────────────────────────────────────────────────────────────────────────────────
-- STEP 0. 기대 키 임시 뷰
-- ─────────────────────────────────────────────────────────────────────────────────────
DROP VIEW IF EXISTS pg_temp.tmp_expected_point_key;
DROP VIEW IF EXISTS pg_temp.tmp_expected_device_key;

CREATE TEMP VIEW tmp_expected_device_key AS
WITH cat AS (
    SELECT category_id, category_parent_id, depth, category_name,
           COALESCE(NULLIF(btrim(category_code), ''),
                    regexp_replace(regexp_replace(btrim(category_name), '\s+', '_', 'g'),
                                   '[^a-zA-Z0-9_가-힣-]', '', 'g')) AS code
      FROM core.tbl_device_category
)
SELECT d.device_id,
       d.device_name,
       d.category_id,
       maj.category_name || ' > ' || mid.category_name || ' > ' || s.category_name AS category_path,
       d.device_key                                                                AS current_key,
       maj.code || '_' || mid.code || '_' || s.code || '_'                         AS expected_prefix,
       CASE WHEN s.depth = 2
             AND NULLIF(maj.code, '') IS NOT NULL
             AND NULLIF(mid.code, '') IS NOT NULL
             AND NULLIF(s.code, '')   IS NOT NULL
             AND NULLIF(btrim(d.device_name), '') IS NOT NULL
            THEN maj.code || '_' || mid.code || '_' || s.code || '_' || btrim(d.device_name)
       END                                                                         AS expected_key
  FROM core.tbl_device d
  LEFT JOIN cat s   ON s.category_id   = d.category_id
  LEFT JOIN cat mid ON mid.category_id = s.category_parent_id
  LEFT JOIN cat maj ON maj.category_id = mid.category_parent_id;

CREATE TEMP VIEW tmp_expected_point_key AS
SELECT p.point_id,
       p.device_id,
       e.device_name,
       p.tag_name,
       p.point_key AS current_key,
       CASE WHEN e.expected_key IS NOT NULL AND NULLIF(btrim(p.tag_name), '') IS NOT NULL
            THEN e.expected_key || '_' || btrim(p.tag_name)
       END         AS expected_key
  FROM core.tbl_device_point p
  JOIN tmp_expected_device_key e ON e.device_id = p.device_id;


-- ─────────────────────────────────────────────────────────────────────────────────────
-- STEP 1. 건수 요약
--   mismatched   : 규칙과 다른 행 → STEP 4 에서 고친다
--   cannot_build : 카테고리가 소분류(depth=2)가 아니거나 코드·이름이 비어 키를 만들 수 없는 행 → 수동 확인
-- ─────────────────────────────────────────────────────────────────────────────────────
SELECT 'device' AS target,
       count(*)                                                                                  AS total,
       count(*) FILTER (WHERE expected_key IS NOT NULL AND current_key IS DISTINCT FROM expected_key) AS mismatched,
       count(*) FILTER (WHERE expected_key IS NULL)                                              AS cannot_build
  FROM tmp_expected_device_key
UNION ALL
SELECT 'point',
       count(*),
       count(*) FILTER (WHERE expected_key IS NOT NULL AND current_key IS DISTINCT FROM expected_key),
       count(*) FILTER (WHERE expected_key IS NULL)
  FROM tmp_expected_point_key;


-- ─────────────────────────────────────────────────────────────────────────────────────
-- STEP 2-1. 어긋난 장비 목록
--   diff_part = 장비명       : 카테고리 부분은 맞고 이름 부분만 다름(예전 장비명으로 남은 경우)
--               카테고리코드 : 앞 부분(대_중_소)부터 다름
-- ─────────────────────────────────────────────────────────────────────────────────────
SELECT device_id,
       category_path,
       device_name,
       current_key,
       expected_key,
       CASE WHEN starts_with(current_key, expected_prefix) THEN '장비명' ELSE '카테고리코드' END AS diff_part,
       (SELECT count(*) FROM core.tbl_device_point p WHERE p.device_id = e.device_id)              AS point_cnt
  FROM tmp_expected_device_key e
 WHERE expected_key IS NOT NULL
   AND current_key IS DISTINCT FROM expected_key
 ORDER BY category_path, device_name;

-- 어긋난 장비를 diff_part·카테고리별로 묶어 보기
SELECT category_path,
       CASE WHEN starts_with(current_key, expected_prefix) THEN '장비명' ELSE '카테고리코드' END AS diff_part,
       count(*) AS device_cnt
  FROM tmp_expected_device_key
 WHERE expected_key IS NOT NULL
   AND current_key IS DISTINCT FROM expected_key
 GROUP BY 1, 2
 ORDER BY 1, 2;

-- STEP 2-2. 키를 만들 수 없는 장비(수동 확인 대상)
SELECT device_id, category_id, category_path, device_name, current_key
  FROM tmp_expected_device_key
 WHERE expected_key IS NULL
 ORDER BY device_id;

-- STEP 2-3. 어긋난 포인트 목록 (장비 키는 맞는데 포인트만 어긋난 경우도 여기 나온다)
SELECT point_id, device_id, device_name, tag_name, current_key, expected_key
  FROM tmp_expected_point_key
 WHERE expected_key IS NOT NULL
   AND current_key IS DISTINCT FROM expected_key
 ORDER BY device_id, tag_name;


-- ─────────────────────────────────────────────────────────────────────────────────────
-- STEP 3. 충돌 점검
--   3-1·3-3 은 0행이어야 STEP 4 진행(바꾼 뒤에도 겹치는 키 — 이름을 먼저 고쳐야 한다).
--   3-2·3-4 는 holder_also_changes = true 면 괜찮다 — 지금 그 키를 쓰는 쪽도 다른 키로 옮겨 가는 경우
--   (두 장비 이름이 서로 바뀌어 키가 맞교환되는 등). STEP 4 가 임시 키를 거쳐 바꾸므로 유니크 위반이 나지 않는다.
--   false 인 행이 있으면 바꾼 뒤에도 겹치니 진행하지 말 것.
-- ─────────────────────────────────────────────────────────────────────────────────────
-- 3-1. 새 device_key 가 서로 겹침(같은 소분류에 같은 이름 장비 등)
SELECT expected_key, array_agg(device_id ORDER BY device_id) AS device_ids
  FROM tmp_expected_device_key
 WHERE expected_key IS NOT NULL
 GROUP BY expected_key
HAVING count(*) > 1;

-- 3-2. 새 device_key 를 다른 장비가 지금 쓰고 있음
SELECT e.device_id, e.device_name, e.current_key, e.expected_key,
       o.device_id AS holder_device_id, o.device_name AS holder_name, o.current_key AS holder_current_key,
       o.expected_key AS holder_expected_key,
       o.expected_key IS NOT NULL AND o.expected_key <> o.current_key AS holder_also_changes
  FROM tmp_expected_device_key e
  JOIN tmp_expected_device_key o ON o.current_key = e.expected_key AND o.device_id <> e.device_id
 WHERE e.current_key IS DISTINCT FROM e.expected_key;

-- 3-3. 새 point_key 가 서로 겹침(같은 장비에 같은 tag_name 등)
SELECT expected_key, array_agg(point_id ORDER BY point_id) AS point_ids
  FROM tmp_expected_point_key
 WHERE expected_key IS NOT NULL
 GROUP BY expected_key
HAVING count(*) > 1;

-- 3-4. 새 point_key 를 다른 포인트가 지금 쓰고 있음
SELECT e.point_id, e.current_key, e.expected_key,
       o.point_id AS holder_point_id, o.device_id AS holder_device_id, o.expected_key AS holder_expected_key,
       o.expected_key IS NOT NULL AND o.expected_key <> o.current_key AS holder_also_changes
  FROM tmp_expected_point_key e
  JOIN tmp_expected_point_key o ON o.current_key = e.expected_key AND o.point_id <> e.point_id
 WHERE e.current_key IS DISTINCT FROM e.expected_key;


-- ─────────────────────────────────────────────────────────────────────────────────────
-- STEP 4. 수정 — 한 트랜잭션. 마지막 검증 SELECT 가 mismatched 0 이면 COMMIT, 아니면 ROLLBACK
-- ─────────────────────────────────────────────────────────────────────────────────────
BEGIN;

-- 4-0. 바꿀 행을 먼저 임시 키로 비운다 — PostgreSQL 유니크는 행마다 바로 검사해서,
--      키 맞교환(A↔B)을 한 번에 UPDATE 하면 중간에 중복 오류가 난다
UPDATE core.tbl_device d
   SET device_key = '__REKEY_' || d.device_id
  FROM tmp_expected_device_key e
 WHERE d.device_id = e.device_id
   AND e.expected_key IS NOT NULL
   AND d.device_key IS DISTINCT FROM e.expected_key;

UPDATE core.tbl_device_point p
   SET point_key = '__REKEY_' || p.point_id
  FROM tmp_expected_point_key e
 WHERE p.point_id = e.point_id
   AND e.expected_key IS NOT NULL
   AND p.point_key IS DISTINCT FROM e.expected_key;

-- 4-1. 장비 키
UPDATE core.tbl_device d
   SET device_key = e.expected_key,
       updated_at = now()
  FROM tmp_expected_device_key e
 WHERE d.device_id = e.device_id
   AND e.expected_key IS NOT NULL
   AND d.device_key IS DISTINCT FROM e.expected_key;

-- 4-2. 포인트 키 (기대값은 카테고리·장비명에서 계산하므로 4-1 결과와 무관하게 같다)
UPDATE core.tbl_device_point p
   SET point_key  = e.expected_key,
       updated_at = now()
  FROM tmp_expected_point_key e
 WHERE p.point_id = e.point_id
   AND e.expected_key IS NOT NULL
   AND p.point_key IS DISTINCT FROM e.expected_key;

-- 4-3. 현재값 테이블의 device_key 복사본 (updated_at 은 건드리지 않는다)
UPDATE core.tbl_device_current_value cv
   SET device_key = d.device_key
  FROM core.tbl_device d
 WHERE cv.device_id = d.device_id
   AND cv.device_key IS DISTINCT FROM d.device_key;

-- 4-4. 검증 — 세 값 모두 0 이어야 한다
SELECT
    (SELECT count(*) FROM tmp_expected_device_key
      WHERE expected_key IS NOT NULL AND current_key IS DISTINCT FROM expected_key) AS device_mismatched,
    (SELECT count(*) FROM tmp_expected_point_key
      WHERE expected_key IS NOT NULL AND current_key IS DISTINCT FROM expected_key) AS point_mismatched,
    (SELECT count(*) FROM core.tbl_device_current_value cv JOIN core.tbl_device d USING (device_id)
      WHERE cv.device_key IS DISTINCT FROM d.device_key)                            AS current_value_mismatched;

-- COMMIT;
-- ROLLBACK;
