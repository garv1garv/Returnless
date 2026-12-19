package com.returnless.external;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class CourierClient {

    private final RestClient restClient;

    public CourierClient(@Value("${returnless.external.courier-base-url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        this.restClient = RestClient.builder()
            .baseUrl(baseUrl)
            .requestFactory(factory)
            .build();
    }

    @CircuitBreaker(name = "courier")
    @Retry(name = "courier")
    @RateLimiter(name = "courier")
    public String fetchShipmentStatus(String externalOrderId) {
        return restClient.get()
            .uri("/courier/shipments/{id}/status", externalOrderId)
            .retrieve()
            .body(String.class);
    }
}
