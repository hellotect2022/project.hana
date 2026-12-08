SELECT code_group, code, code_name, sort_order
  FROM tbl_code
 WHERE CAST(:codeGroup AS varchar) IS NULL OR code_group = CAST(:codeGroup AS varchar)
 ORDER BY code_group, sort_order, code
