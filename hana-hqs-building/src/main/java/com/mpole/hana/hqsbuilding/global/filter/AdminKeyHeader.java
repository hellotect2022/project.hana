package com.mpole.hana.hqsbuilding.global.filter;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 문서용 — 관리 API 메서드에 X-Admin-Key 헤더를 표시한다. 실제 검사는 {@link AdminKeyFilter}. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Parameter(name = AdminKeyFilter.HEADER, in = ParameterIn.HEADER, required = true,
        description = "관리 API 키 (application-*.yml 의 ADMIN_API_KEY)")
public @interface AdminKeyHeader {
}
