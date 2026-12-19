package com.returnless.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
public class OrderEventConsumer {
    private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String dlqTopic;
    private final int maxRetries;

    public OrderEventConsumer(KafkaTemplate<String, String> kafkaTemplate,
                              @Value("${returnless.kafka.dlq-topic}") String dlqTopic,
                              @Value("${returnless.kafka.max-retries:3}") int maxRetries) {
        this.kafkaTemplate = kafkaTemplate;
        this.dlqTopic = dlqTopic;
        this.maxRetries = maxRetries;
    }

    @KafkaListener(topics = "${returnless.kafka.events-topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void onMessage(@Payload String payload,
                          @Header(name = "kafka_receivedMessageKey", required = false) String key) {
        int attempt = 0;
        while (true) {
            try {
                attempt++;
                process(payload, key);
                return;
            } catch (Exception e) {
                if (attempt >= maxRetries) {
                    log.error("Sending poison message key={} to DLQ {} after {} attempts: {}", key, dlqTopic, attempt, e.getMessage());
                    kafkaTemplate.send(dlqTopic, key != null ? key : "unknown", payload);
                    return;
                }
                long backoffMs = 100L * (1L << (attempt - 1));
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    protected void process(String payload, String key) {
        // Phase 1: structured event logging; state machine + rules risk evaluator wired in service/tests.
        log.info("Processed order event key={} bytes={}", key, payload != null ? payload.length() : 0);
    }
}
