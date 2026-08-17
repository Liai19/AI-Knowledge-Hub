package com.fitai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class RestClientConfig {

    /**
     * 统一 RestClient.Builder（带超时）。测试中 MockRestServiceServer 会替换其 requestFactory，
     * 因此各 Service 构建 RestClient 时不要再次调用 requestFactory()。
     */
    @Bean
    public RestClient.Builder restClientBuilder(EmbeddingProperties embeddingProperties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(embeddingProperties.getTimeoutSeconds()));
        return RestClient.builder().requestFactory(factory);
    }
}
