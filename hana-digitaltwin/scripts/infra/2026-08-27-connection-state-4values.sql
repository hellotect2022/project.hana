-- ConnectionState 4값 전환 데이터 이관
--   CONNECTED("연결됨") → NORMAL("정상") 로 대체, ABNORMAL("이상") 추가, DISCONNECTED 라벨만 "통신끊김" 으로 변경.
-- 배포 전 1회 실행. 미실행 시 기존 'CONNECTED' 행을 읽을 때 enum 역직렬화 예외(IllegalArgumentException)로
-- 해당 장비 조회 API 가 실패한다(@Enumerated(EnumType.STRING)).
-- 실행 순서: 이 SQL → 새 코드 배포.

BEGIN;

-- 1) 상태 정본(v2.1 이후 판독 소스)
UPDATE core.tbl_device_current_value
   SET connection_state = 'NORMAL'
 WHERE connection_state = 'CONNECTED';

-- 2) 인프라 마스터
UPDATE core.tbl_device_infra
   SET network_state = 'NORMAL'
 WHERE network_state = 'CONNECTED';

-- 3) 폐기 예정 컬럼(판독에서 제외됐지만 엔티티 매핑이 남아 있어 역직렬화 대상 — 함께 정리)
UPDATE core.tbl_device
   SET connection_state = 'NORMAL'
 WHERE connection_state = 'CONNECTED';

-- 확인: 아래 3개 쿼리 결과가 모두 0 이어야 정상
-- SELECT COUNT(*) FROM core.tbl_device_current_value WHERE connection_state NOT IN ('NORMAL','ABNORMAL','DISCONNECTED','UNKNOWN');
-- SELECT COUNT(*) FROM core.tbl_device_infra        WHERE network_state    NOT IN ('NORMAL','ABNORMAL','DISCONNECTED','UNKNOWN');
-- SELECT COUNT(*) FROM core.tbl_device             WHERE connection_state IS NOT NULL
--   AND connection_state NOT IN ('NORMAL','ABNORMAL','DISCONNECTED','UNKNOWN');

COMMIT;
