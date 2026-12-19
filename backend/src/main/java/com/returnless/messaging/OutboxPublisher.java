package com.returnless.messaging;

import com.returnless.persistence.OutboxEntity;
import com.returnless.persistence.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String eventsTopic;
    private final int batchSize;

    public OutboxPublisher(OutboxRepository outboxRepository,
                           KafkaTemplate<String, String> kafkaTemplate,
                           @Value("${returnless.kafka.events-topic}") String eventsTopic,
                           @Value("${returnless.outbox.batch-size:50}") int batchSize) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.eventsTopic = eventsTopic;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${returnless.outbox.poll-ms:500}")
    @Transactional
    public void publishPending() {
        List<OutboxEntity> pending = outboxRepository.findByPublishedFalseOrderByCreatedAtAsc(PageRequest.of(0, batchSize));
        for (OutboxEntity entry : pending) {
            try {
                kafkaTemplate.send(eventsTopic, entry.getAggregateId(), entry.getPayload()).get();
                entry.setPublished(true);
                entry.setPublishedAt(Instant.now());
                entry.setLastError(null);
                outboxRepository.save(entry);
            } catch (Exception e) {
                entry.setAttempts(entry.getAttempts() + 1);
                entry.setLastError(e.getMessage());
                outboxRepository.save(entry);
                log.warn("Failed to publish outbox event id={} attempt={}: {}", entry.getId(), entry.getAttempts(), e.getMessage());
            }
        }
    }
}
