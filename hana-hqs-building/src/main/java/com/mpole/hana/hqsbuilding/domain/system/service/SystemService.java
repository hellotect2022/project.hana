package com.mpole.hana.hqsbuilding.domain.system.service;

import com.mpole.hana.hqsbuilding.domain.system.dto.DbInfoResponse;
import com.mpole.hana.hqsbuilding.domain.system.dto.ErrorCodeResponse;
import com.mpole.hana.hqsbuilding.domain.system.repository.SystemRepository;
import com.mpole.hana.hqsbuilding.global.exception.ErrorCodeRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SystemService {

    private final SystemRepository systemRepository;
    private final ErrorCodeRegistry errorCodeRegistry;

    @Transactional(readOnly = true)
    public DbInfoResponse getDbInfo() {
        return systemRepository.findDbInfo();
    }

    public List<ErrorCodeResponse> getErrorCodes(String group) {
        return errorCodeRegistry.all().stream()
                .map(ErrorCodeResponse::from)
                .filter(c -> group == null || group.isBlank() || c.group().equalsIgnoreCase(group))
                .toList();
    }
}
