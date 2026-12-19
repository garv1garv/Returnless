package com.returnless;

import com.returnless.persistence.OrderEventRepository;
import com.returnless.persistence.OutboxRepository;
import com.returnless.security.HmacVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WebhookAcceptanceTest {

    @Autowired MockMvc mockMvc;
    @Autowired OrderEventRepository orderEventRepository;
    @Autowired OutboxRepository outboxRepository;

    private final UUID storeId = UUID.randomUUID();
    private final String secret = "test_shopify_secret";

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
        orderEventRepository.deleteAll();
    }

    @Test
    void validSignatureAccepted_badSignatureRejected_oldTimestampRejected() throws Exception {
        byte[] body = "{\"id\":\"ord-100\",\"total_price\":\"2500\"}".getBytes(StandardCharsets.UTF_8);
        String validHmac = HmacVerifier.computeBase64(body, secret);
        String freshTs = String.valueOf(Instant.now().getEpochSecond());
        String oldTs = String.valueOf(Instant.now().minusSeconds(3600).getEpochSecond());

        // Valid signature + fresh timestamp -> 200
        mockMvc.perform(post("/webhooks/shopify/{storeId}", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Shopify-Hmac-Sha256", validHmac)
                .header("X-Shopify-Webhook-Id", "wh-valid-1")
                .header("X-Shopify-Topic", "orders/create")
                .header("X-Webhook-Timestamp", freshTs)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accepted").value(true))
            .andExpect(jsonPath("$.duplicate").value(false));

        // Bad signature -> 401
        mockMvc.perform(post("/webhooks/shopify/{storeId}", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Shopify-Hmac-Sha256", "invalid-hmac")
                .header("X-Shopify-Webhook-Id", "wh-bad-1")
                .header("X-Shopify-Topic", "orders/create")
                .header("X-Webhook-Timestamp", freshTs)
                .content(body))
            .andExpect(status().isUnauthorized());

        // Old timestamp -> 401
        mockMvc.perform(post("/webhooks/shopify/{storeId}", storeId)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Shopify-Hmac-Sha256", validHmac)
                .header("X-Shopify-Webhook-Id", "wh-old-1")
                .header("X-Shopify-Topic", "orders/create")
                .header("X-Webhook-Timestamp", oldTs)
                .content(body))
            .andExpect(status().isUnauthorized());

        assertThat(orderEventRepository.count()).isEqualTo(1);
        assertThat(outboxRepository.count()).isEqualTo(1);
    }

    @Test
    void sameEventSent100TimesCausesExactlyOneEffect() throws Exception {
        byte[] body = "{\"id\":\"ord-dup\",\"total_price\":\"1500\"}".getBytes(StandardCharsets.UTF_8);
        String validHmac = HmacVerifier.computeBase64(body, secret);
        String freshTs = String.valueOf(Instant.now().getEpochSecond());

        for (int i = 0; i < 100; i++) {
            mockMvc.perform(post("/webhooks/shopify/{storeId}", storeId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Shopify-Hmac-Sha256", validHmac)
                    .header("X-Shopify-Webhook-Id", "wh-dup-same-key")
                    .header("X-Shopify-Topic", "orders/create")
                    .header("X-Webhook-Timestamp", freshTs)
                    .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true));
        }

        assertThat(orderEventRepository.count()).isEqualTo(1);
        assertThat(outboxRepository.count()).isEqualTo(1);
    }
}
