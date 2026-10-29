package com.mpole.hana.digitaltwin.system.service;

import com.mpole.hana.digitaltwin.audit.dto.AuditLogPurgeResult;
import com.mpole.hana.digitaltwin.audit.repository.AccessLogRepository;
import com.mpole.hana.digitaltwin.audit.repository.UsageLogRepository;
import com.mpole.hana.digitaltwin.audit.service.AuditLogPurgeService;
import com.mpole.hana.digitaltwin.realtime.service.DeviceValueHistoryPurgeService;
import com.mpole.hana.digitaltwin.system.dto.LogRetentionBatchUpdateRequest;
import com.mpole.hana.digitaltwin.system.dto.LogRetentionPolicyRequest;
import com.mpole.hana.digitaltwin.system.dto.LogRetentionPolicyResponse;
import com.mpole.hana.digitaltwin.system.dto.LogRetentionPurgeResponse;
import com.mpole.hana.digitaltwin.system.entity.LogRetentionPolicy;
import com.mpole.hana.digitaltwin.system.repository.LogRetentionPolicyRepository;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class LogRetentionService {

    private static final Map<String, String> POLICY_LABELS = Map.of(
            LogRetentionPolicy.KEY_ACCESS_LOG, "접속 로그 (로그인·로그아웃)",
            LogRetentionPolicy.KEY_USAGE_LOG, "사용 로그 (메뉴 진입)",
            LogRetentionPolicy.KEY_DEVICE_VALUE_HISTORY, "장비 실시간 값 이력"
    );

    private final LogRetentionPolicyRepository policyRepository;
    private final AuditLogPurgeService auditLogPurgeService;
    private final DeviceValueHistoryPurgeService deviceValueHistoryPurgeService;


    public List<LogRetentionPolicyResponse> getPolicies() {
        return policyRepository.findAll().stream()
                .sorted((a, b) -> a.getPolicyKey().compareTo(b.getPolicyKey()))
                .map(policy -> LogRetentionPolicyResponse.from(
                        policy,
                        POLICY_LABELS.getOrDefault(policy.getPolicyKey(), policy.getPolicyKey())
                ))
                .toList();
    }

    @Transactional
    public void updatePolicies(LogRetentionBatchUpdateRequest request) {
        for (LogRetentionPolicyRequest item : request.policies()) {
            LogRetentionPolicy policy = policyRepository.findByPolicyKey(item.policyKey())
                    .orElseThrow(() -> new IllegalArgumentException("알 수 없는 정책: " + item.policyKey()));

            policy.updateRetentionDays(item.retentionDays());
        }
    }
    /**
     * 설정된 보관 일수보다 오래된 로그 삭제. 스케줄러·수동 실행 공통.
     * 2026-10-28: 값 이력(DEVICE_VALUE_HISTORY)도 함께. 로그 삭제는 AuditLogPurgeService 가 자체 트랜잭션으로,
     * 값 이력은 트랜잭션 밖에서 따로 돈다 — 하나가 실패해도 다른 쪽이 되돌려지지 않게 여기에는 트랜잭션을 두지 않는다.
     */
    public LogRetentionPurgeResponse purgeExpiredLogs() {
        OffsetDateTime now = OffsetDateTime.now();

        int accessDays = policyRepository.findByPolicyKey(LogRetentionPolicy.KEY_ACCESS_LOG)
                .map(LogRetentionPolicy::getRetentionDays)
                .orElse(90);

        int usageDays = policyRepository.findByPolicyKey(LogRetentionPolicy.KEY_USAGE_LOG)
                .map(LogRetentionPolicy::getRetentionDays)
                .orElse(90);

        OffsetDateTime accessCutoff = now.minusDays(accessDays);
        OffsetDateTime usageCutoff = now.minusDays(usageDays);

        AuditLogPurgeResult auditLogPurgeResult = auditLogPurgeService.purgeBefore(accessCutoff,usageCutoff);

        int valueHistoryDays = policyRepository.findByPolicyKey(LogRetentionPolicy.KEY_DEVICE_VALUE_HISTORY)
                .map(LogRetentionPolicy::getRetentionDays)
                .orElse(365);
        int droppedChunks = deviceValueHistoryPurgeService.purgeBefore(now.minusDays(valueHistoryDays));

        return new LogRetentionPurgeResponse(auditLogPurgeResult.deletedAccessRows(), auditLogPurgeResult.deletedUsageRows(),
                accessDays, usageDays, droppedChunks, valueHistoryDays);
    }


}
