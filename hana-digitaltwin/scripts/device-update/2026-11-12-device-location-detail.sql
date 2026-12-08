-- 장비 상세 위치(자유 입력) 컬럼 추가 (2026-11-12)
-- Device.locationDetail. ddl-auto=update 로도 생기지만 운영 반영 기록용으로 남긴다.
-- NULL 허용·기본값 없음 → 기존 행 재기록 없이 즉시 완료(메타데이터 변경만)
ALTER TABLE core.tbl_device ADD COLUMN IF NOT EXISTS location_detail varchar(255);
COMMENT ON COLUMN core.tbl_device.location_detail IS '상세 위치(자유 입력) — 예: 12층 남측 회의실 천장';
