package com.returnless.external;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ShopifyClient {

    private final RestClient restClient;

    public ShopifyClient(@Value("${returnless.external.shopify-base-url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        this.restClient = RestClient.builder()
            .baseUrl(baseUrl)
            .requestFactory(factory)
            .build();
    }

    @CircuitBreaker(name = "shopify")
    @Retry(name = "shopify")
    public String fetchRecentOrders() {
        return restClient.get()
            .uri("/admin/api/2024-10/orders.json?status=any&limit=50")
            .retrieve()
            .body(String.class);
    }
}
