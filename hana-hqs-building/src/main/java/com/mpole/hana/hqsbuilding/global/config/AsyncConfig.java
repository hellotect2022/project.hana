package com.mpole.hana.hqsbuilding.global.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @Async · @Scheduled 활성화.
 *
 * <p>실행기는 Spring Boot 자동 구성을 쓴다. {@code spring.threads.virtual.enabled=true} 이므로
 * 둘 다 Virtual Thread 기반이고, 동시 실행 수는 application.yml 의
 * {@code spring.task.execution.simple.concurrency-limit} ·
 * {@code spring.task.scheduling.simple.concurrency-limit} 로 제한한다.
 *
 * <p>여기서 {@code getAsyncExecutor()} 를 오버라이드하지 않는다 — 오버라이드하면 자동 구성 실행기와
 * yml 설정이 무시된다.
 */
@Slf4j
@EnableAsync
@EnableScheduling
@Configuration(proxyBeanMethods = false)
public class AsyncConfig implements AsyncConfigurer {

    /** void 반환 @Async 메서드의 예외는 호출자에게 전달되지 않으므로 여기서 로그로 남긴다. */
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (ex, method, params) ->
                log.error("비동기 작업 실패 method={}.{}", method.getDeclaringClass().getSimpleName(), method.getName(), ex);
    }
}
