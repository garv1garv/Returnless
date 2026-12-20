package com.returnless.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.returnless.domain.OrderState;
import com.returnless.domain.RulesRiskEvaluator;
import com.returnless.persistence.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.UUID;

@Component
public class OrderEventConsumer {
    private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);
    private static final UUID DEFAULT_STORE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String dlqTopic;
    private final int maxRetries;
    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final DecisionRepository decisionRepository;
    private final ActionRepository actionRepository;
    private final HoldoutAssignmentRepository holdoutRepository;
    private final RulesRiskEvaluator riskEvaluator;

    public OrderEventConsumer(KafkaTemplate<String, String> kafkaTemplate,
                              @Value("${returnless.kafka.dlq-topic}") String dlqTopic,
                              @Value("${returnless.kafka.max-retries:3}") int maxRetries,
                              ObjectMapper objectMapper,
                              OrderRepository orderRepository,
                              DecisionRepository decisionRepository,
                              ActionRepository actionRepository,
                              HoldoutAssignmentRepository holdoutRepository,
                              RulesRiskEvaluator riskEvaluator) {
        this.kafkaTemplate = kafkaTemplate;
        this.dlqTopic = dlqTopic;
        this.maxRetries = maxRetries;
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.decisionRepository = decisionRepository;
        this.actionRepository = actionRepository;
        this.holdoutRepository = holdoutRepository;
        this.riskEvaluator = riskEvaluator;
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

    @Transactional
    protected void process(String payload, String key) throws Exception {
        if (payload == null || payload.isBlank()) {
            return;
        }
        JsonNode root = objectMapper.readTree(payload);
        String extOrderId = root.path("id").asText(key != null ? key : UUID.randomUUID().toString());
        boolean isCod = root.path("cod").asBoolean(true);
        BigDecimal codAmount = new BigDecimal(root.path("total_price").asText("0"));
        boolean firstTime = root.path("first_time_buyer").asBoolean(false);
        String address = root.path("shipping_address").path("address1").asText("");
        String pincode = root.path("shipping_address").path("zip").asText("");

        OrderEntity order = orderRepository.findByStoreIdAndExternalOrderId(DEFAULT_STORE_ID, extOrderId)
            .orElseGet(() -> {
                OrderEntity o = new OrderEntity();
                o.setStoreId(DEFAULT_STORE_ID);
                o.setExternalOrderId(extOrderId);
                o.setState(OrderState.PLACED.name());
                return o;
            });
        order.setCod(isCod);
        order.setCodAmount(codAmount);
        order.setFirstTimeBuyer(firstTime);
        order.setAddressText(address);
        order.setPincode(pincode);
        order.setUpdatedAt(Instant.now());
        order = orderRepository.save(order);

        var eval = riskEvaluator.evaluate(isCod, codAmount, firstTime, address);
        DecisionEntity dec = new DecisionEntity();
        dec.setOrderId(order.getId());
        dec.setRiskProbability(eval.probability());
        dec.setRiskBand(eval.band());
        dec.setRecommendedAction(eval.recommendedAction());
        dec.setReasonsJson(objectMapper.writeValueAsString(eval.reasons()));
        dec.setModelVersion(eval.modelVersion());
        dec = decisionRepository.save(dec);

        if (holdoutRepository.findByOrderId(order.getId()).isEmpty()) {
            HoldoutAssignmentEntity holdout = new HoldoutAssignmentEntity();
            holdout.setOrderId(order.getId());
            holdout.setHoldout(!"green".equals(eval.band()) && isTenPercentHoldout(extOrderId));
            holdoutRepository.save(holdout);
        }

        ActionEntity action = new ActionEntity();
        action.setOrderId(order.getId());
        action.setDecisionId(dec.getId());
        action.setActionType(eval.recommendedAction());
        action.setStatus("green".equals(eval.band()) ? "APPROVED" : "PENDING");
        actionRepository.save(action);

        log.info("Processed order={} band={} action={}", extOrderId, eval.band(), eval.recommendedAction());
    }

    private boolean isTenPercentHoldout(String orderId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(("returnless-holdout-v1:" + orderId).getBytes(StandardCharsets.UTF_8));
            int bucket = ((digest[0] & 0xFF) << 8) | (digest[1] & 0xFF);
            return (bucket / 65536.0) < 0.10;
        } catch (Exception e) {
            return false;
        }
    }
}
