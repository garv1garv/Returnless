package com.returnless;

import com.returnless.messaging.OutboxPublisher;
import com.returnless.persistence.OutboxEntity;
import com.returnless.persistence.OutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class OutboxDurabilityTest {

    @Autowired OutboxRepository outboxRepository;
    @Autowired OutboxPublisher outboxPublisher;

    @MockBean KafkaTemplate<String, String> kafkaTemplate;

    @BeforeEach
    void setup() {
        outboxRepository.deleteAll();
    }

    @Test
    void killingWorkerMidFlowLosesNoEventsAfterRestart() {
        for (int i = 0; i < 3; i++) {
            OutboxEntity e = new OutboxEntity();
            e.setAggregateType("order_event");
            e.setAggregateId("evt-" + i);
            e.setEventType("shopify.orders/create");
            e.setPayload("{\"i\":" + i + "}");
            outboxRepository.save(e);
        }

        // Simulate broker outage / worker failure
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
            .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")));

        outboxPublisher.publishPending();
        assertThat(outboxRepository.findAll()).allMatch(e -> !e.isPublished() && e.getAttempts() == 1);

        // Simulate restart / broker recovery
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));

        outboxPublisher.publishPending();
        assertThat(outboxRepository.findAll()).allMatch(OutboxEntity::isPublished);
    }
}
