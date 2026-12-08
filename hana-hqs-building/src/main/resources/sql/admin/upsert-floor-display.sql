INSERT INTO tbl_floor_display (floor_code, display_name, partner_floor_id, sort_order, visible, unity_floor_key, updated_at)
VALUES (:floorCode, :displayName, :partnerFloorId, :sortOrder, :visible, :unityFloorKey, now())
ON CONFLICT (floor_code) DO UPDATE
   SET display_name     = EXCLUDED.display_name,
       partner_floor_id = EXCLUDED.partner_floor_id,
       sort_order       = EXCLUDED.sort_order,
       visible          = EXCLUDED.visible,
       unity_floor_key  = EXCLUDED.unity_floor_key,
       updated_at       = now()
