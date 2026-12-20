package com.returnless.ingestion;

import com.returnless.persistence.OrderEventEntity;
import com.returnless.persistence.OrderEventRepository;
import com.returnless.persistence.OutboxEntity;
import com.returnless.persistence.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

@Service
public class WebhookIngestionService {
    private static final Logger log = LoggerFactory.getLogger(WebhookIngestionService.class);

    private final OrderEventRepository orderEventRepository;
    private final OutboxRepository outboxRepository;
    private final TransactionTemplate transactionTemplate;

    public WebhookIngestionService(OrderEventRepository orderEventRepository,
                                   OutboxRepository outboxRepository,
                                   TransactionTemplate transactionTemplate) {
        this.orderEventRepository = orderEventRepository;
        this.outboxRepository = outboxRepository;
        this.transactionTemplate = transactionTemplate;
    }

    public record IngestResult(boolean accepted, boolean duplicate, UUID eventId) {}

    public IngestResult ingest(UUID storeId,
                               String source,
                               String topic,
                               String idempotencyKey,
                               String rawPayload,
                               String headersJson,
                               Instant eventTimestamp) {
        try {
            UUID savedId = transactionTemplate.execute(status -> {
                OrderEventEntity event = new OrderEventEntity();
                event.setStoreId(storeId);
                event.setSource(source);
                event.setTopic(topic);
                event.setIdempotencyKey(idempotencyKey);
                event.setRawPayload(rawPayload);
                event.setHeadersJson(headersJson);
                event.setEventTimestamp(eventTimestamp);

                OrderEventEntity saved = orderEventRepository.saveAndFlush(event);
                OutboxEntity outbox = new OutboxEntity();
                outbox.setAggregateType("order_event");
                outbox.setAggregateId(saved.getId().toString());
                outbox.setEventType(source + "." + topic);
                outbox.setPayload(rawPayload);
                outboxRepository.save(outbox);
                return saved.getId();
            });
            return new IngestResult(true, false, savedId);
        } catch (DataIntegrityViolationException dup) {
            log.info("Duplicate webhook ignored: source={} idempotencyKey={}", source, idempotencyKey);
            return new IngestResult(true, true, null);
        }
    }
}
