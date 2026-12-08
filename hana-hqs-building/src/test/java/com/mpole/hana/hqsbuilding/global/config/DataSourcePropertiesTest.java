package com.mpole.hana.hqsbuilding.global.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * application.yml 의 ${DB_*} 가 application-local.yml 의 키로 채워지는지 확인한다.
 * 자동 구성을 쓰지 않는 빈 설정 클래스로 띄우므로 DB 에 접속하지 않는다.
 */
@SpringBootTest(classes = DataSourcePropertiesTest.Empty.class)
class DataSourcePropertiesTest {

    @Configuration
    static class Empty {
    }

    @Autowired
    Environment env;

    @Test
    void local_프로필_값으로_datasource_url_이_채워진다() {
        assertThat(env.getActiveProfiles()).isEmpty();
        assertThat(env.getDefaultProfiles()).containsExactly("local");
        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://" + env.getProperty("DB_HOST") + ":"
                        + env.getProperty("DB_PORT") + "/" + env.getProperty("DB_NAME")
                        + "?currentSchema=hqs_building")   // 전용 스키마 고정 (하나드림 core 와 분리)
                .doesNotContain("${");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo(env.getProperty("DB_USERNAME"));
    }
}
