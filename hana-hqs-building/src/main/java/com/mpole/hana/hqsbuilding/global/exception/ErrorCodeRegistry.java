package com.mpole.hana.hqsbuilding.global.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 프로젝트 안의 모든 {@link ErrorCode} enum 을 시작할 때 찾아 모은다.
 *
 * <ul>
 *   <li>새 enum 을 만들어 {@code ErrorCode} 를 구현하기만 하면 자동으로 등록된다 (따로 목록에 추가할 필요 없음).</li>
 *   <li>코드 이름 · 번호가 enum 사이에서 겹치면 <b>서버 시작이 실패</b>한다.</li>
 *   <li>{@code GET /api/v1/system/error-codes} 가 이 목록을 돌려준다.</li>
 * </ul>
 */
@Slf4j
@Component
public class ErrorCodeRegistry {

    private final List<ErrorCode> codes;

    public ErrorCodeRegistry() {
        this(scan(ClassUtils.getPackageName(ErrorCodeRegistry.class).replaceAll("\\.global\\.exception$", "")));
    }

    ErrorCodeRegistry(List<ErrorCode> codes) {
        validate(codes);
        this.codes = codes.stream().sorted(Comparator.comparingInt(ErrorCode::no)).toList();
        log.info("에러 코드 {}개 등록", this.codes.size());
    }

    public List<ErrorCode> all() {
        return codes;
    }

    private static List<ErrorCode> scan(String basePackage) {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(ErrorCode.class));
        List<ErrorCode> found = new ArrayList<>();
        for (BeanDefinition bd : scanner.findCandidateComponents(basePackage)) {
            Class<?> type = ClassUtils.resolveClassName(bd.getBeanClassName(), ErrorCodeRegistry.class.getClassLoader());
            if (type.isEnum()) {
                for (Object constant : type.getEnumConstants()) {
                    found.add((ErrorCode) constant);
                }
            }
        }
        return found;
    }

    private static void validate(List<ErrorCode> codes) {
        Map<String, ErrorCode> byCode = new HashMap<>();
        Map<Integer, ErrorCode> byNo = new HashMap<>();
        for (ErrorCode c : codes) {
            ErrorCode dupCode = byCode.put(c.code(), c);
            if (dupCode != null) {
                throw new IllegalStateException("에러 코드 이름 중복: " + c.code()
                        + " (" + owner(dupCode) + ", " + owner(c) + ")");
            }
            ErrorCode dupNo = byNo.put(c.no(), c);
            if (dupNo != null) {
                throw new IllegalStateException("에러 번호 중복: " + c.no()
                        + " (" + owner(dupNo) + "." + dupNo.code() + ", " + owner(c) + "." + c.code() + ")");
            }
        }
    }

    private static String owner(ErrorCode c) {
        return c.getClass().getSimpleName();
    }
}
