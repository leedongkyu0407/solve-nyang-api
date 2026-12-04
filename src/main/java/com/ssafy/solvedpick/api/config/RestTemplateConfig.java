package com.ssafy.solvedpick.api.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class RestTemplateConfig {

    /**
     * solved.ac 공식 API(v4)는 모든 요청에 앱 자격 증명 헤더를 요구한다.
     * https://backstage.solved.ac/developer/docs
     */
    @Bean
    public RestTemplate restTemplate(
            RestTemplateBuilder builder,
            @Value("${API.CLIENT_ID}") String clientId,
            @Value("${API.CLIENT_SECRET}") String clientSecret
    ) {
        return builder
                .connectTimeout(Duration.ofSeconds(3))
                .readTimeout(Duration.ofSeconds(5))
                .defaultHeader("x-client-id", clientId)
                .defaultHeader("x-client-secret", clientSecret)
                .build();
    }
}
