-- {table} 은 코드의 고정 enum 값으로만 치환된다 (외부 입력 아님)
SELECT count(*) FROM {table} WHERE deleted_at IS NULL
