-- DB 접속 확인용: 현재 DB 이름 · 버전 · 서버 시각
SELECT current_database() AS database,
       version()          AS version,
       now()              AS server_time
