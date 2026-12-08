INSERT INTO tbl_code (code_group, code, code_name, sort_order)
VALUES (:codeGroup, :code, :codeName, :sortOrder)
ON CONFLICT (code_group, code) DO UPDATE
   SET code_name  = EXCLUDED.code_name,
       sort_order = EXCLUDED.sort_order
