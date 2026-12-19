package com.returnless;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.returnless.external.CourierClient;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class CourierResilienceTest {

    static WireMockServer wireMock;

    @Autowired CourierClient courierClient;
    @Autowired CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeAll
    static void startWireMock() {
        wireMock = new WireMockServer(18089);
        wireMock.start();
    }

    @AfterAll
    static void stopWireMock() {
        if (wireMock != null) {
            wireMock.stop();
        }
    }

    @Test
    void flakyCourierTriggersRetriesAndOpensCircuitBreaker() {
        wireMock.stubFor(WireMock.get(WireMock.urlPathMatching("/courier/shipments/.*/status"))
            .willReturn(WireMock.serverError()));

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("courier");
        cb.reset();

        assertThatThrownBy(() -> courierClient.fetchShipmentStatus("ORD-FLAKY-1"))
            .isInstanceOf(Exception.class);
        assertThatThrownBy(() -> courierClient.fetchShipmentStatus("ORD-FLAKY-2"))
            .isInstanceOf(Exception.class);
        assertThatThrownBy(() -> courierClient.fetchShipmentStatus("ORD-FLAKY-3"))
            .isInstanceOf(Exception.class);

        // Should have retried multiple times and transitioned to OPEN
        assertThat(wireMock.getAllServeEvents().size()).isGreaterThanOrEqualTo(3);
        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }
}
