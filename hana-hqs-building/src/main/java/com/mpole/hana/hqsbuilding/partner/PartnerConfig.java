package com.mpole.hana.hqsbuilding.partner;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

/**
 * Partner API 용 RestClient.
 *
 * <p>JDK HttpClient 기반({@link JdkClientHttpRequestFactory}) — 기본 HttpURLConnection 은 401 응답 본문을
 * 잃어버리는 문제가 있었다(하나드림 task-wc-button-kafka 전례). 401 본문의 code(IF220·IF243)를 읽어야 한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PartnerProperties.class)
public class PartnerConfig {

    @Bean
    RestClient partnerRestClient(PartnerProperties props) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(props.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(props.readTimeout());
        return RestClient.builder()
                .baseUrl(props.baseUrl())
                .requestFactory(factory)
                .build();
    }
}
