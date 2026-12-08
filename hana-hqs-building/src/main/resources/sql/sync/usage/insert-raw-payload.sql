INSERT INTO tbl_raw_payload (endpoint, fetched_at, item_count, payload)
VALUES (:endpoint, :fetchedAt, :itemCount, CAST(:payload AS jsonb))
