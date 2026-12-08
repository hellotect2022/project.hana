-- 공간 보완 정보 저장 (전체 교체 — 보내지 않은 값은 NULL/기본값이 된다)
INSERT INTO tbl_space_ext (space_type, space_id, zone_name, usage_name, building_name, capacity, grid_cols,
                           unity_object_key, hidden, memo, updated_at)
VALUES (:spaceType, :spaceId, :zoneName, :usageName, :buildingName, :capacity, :gridCols,
        :unityObjectKey, :hidden, :memo, now())
ON CONFLICT (space_type, space_id) DO UPDATE
   SET zone_name        = EXCLUDED.zone_name,
       usage_name       = EXCLUDED.usage_name,
       building_name    = EXCLUDED.building_name,
       capacity         = EXCLUDED.capacity,
       grid_cols        = EXCLUDED.grid_cols,
       unity_object_key = EXCLUDED.unity_object_key,
       hidden           = EXCLUDED.hidden,
       memo             = EXCLUDED.memo,
       updated_at       = now()
