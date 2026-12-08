package com.mpole.hana.hqsbuilding.sync;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 동기화 설정 ({@code app.sync}). cron 값은 각 잡의 {@code @Scheduled} 가 직접 읽는다.
 *
 * @param enabled                false 면 스케줄 실행 안 함 (수동 트리거 API 는 동작). 운영 서버 한 대에서만 true
 * @param masterOnStartup        기동 직후 마스터 동기화 1회
 * @param usageIntervalMinutes   이용 스냅샷 주기(분) — 슬롯 절삭·평균 사용시간 계수. usage-cron 과 반드시 일치
 * @param masterDeleteGuardRatio 수신 건수가 기존 활성 건수 × 이 비율 미만이면 소프트 삭제 생략 (부분 장애 보호)
 * @param businessStartHour      기간 사용률 계산 구간 시작 시 (KST, 포함)
 * @param businessEndHour        기간 사용률 계산 구간 끝 시 (KST, 제외)
 * @param retention              보존 기간
 */
@ConfigurationProperties("app.sync")
public record SyncProperties(
        boolean enabled,
        boolean masterOnStartup,
        int usageIntervalMinutes,
        double masterDeleteGuardRatio,
        int businessStartHour,
        int businessEndHour,
        Retention retention
) {
    public record Retention(int seatSnapshotDays, int floorSnapshotDays, int congestionDays,
                            int syncLogDays, int rawPayloadDays) {
    }
}
