package com.returnless.web;

import com.returnless.persistence.*;
import com.returnless.security.SecretEncryptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/v1")
public class PublicApiController {

    private final StoreRepository storeRepository;
    private final OrderRepository orderRepository;
    private final DecisionRepository decisionRepository;
    private final ActionRepository actionRepository;
    private final HoldoutAssignmentRepository holdoutRepository;
    private final SecretEncryptor secretEncryptor;

    public PublicApiController(StoreRepository storeRepository,
                               OrderRepository orderRepository,
                               DecisionRepository decisionRepository,
                               ActionRepository actionRepository,
                               HoldoutAssignmentRepository holdoutRepository,
                               SecretEncryptor secretEncryptor) {
        this.storeRepository = storeRepository;
        this.orderRepository = orderRepository;
        this.decisionRepository = decisionRepository;
        this.actionRepository = actionRepository;
        this.holdoutRepository = holdoutRepository;
        this.secretEncryptor = secretEncryptor;
    }

    @PostMapping("/stores/connect")
    public ResponseEntity<Map<String, Object>> connectStore(@RequestBody Map<String, Object> body) {
        String shopDomain = String.valueOf(body.getOrDefault("shop_domain", "")).trim();
        if (shopDomain.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "shop_domain_required"));
        }
        StoreEntity store = storeRepository.findByShopDomain(shopDomain).orElseGet(StoreEntity::new);
        store.setShopDomain(shopDomain);
        if (body.get("access_token") instanceof String token && !token.isBlank()) {
            store.setShopifyAccessTokenEnc(secretEncryptor.encrypt(token));
        }
        if (body.get("webhook_secret") instanceof String secret && !secret.isBlank()) {
            store.setShopifyWebhookSecretEnc(secretEncryptor.encrypt(secret));
        }
        StoreEntity saved = storeRepository.save(store);
        return ResponseEntity.ok(Map.of(
            "store_id", saved.getId(),
            "shop_domain", saved.getShopDomain(),
            "trust_dial", saved.getTrustDial(),
            "kill_switch", saved.isKillSwitch()
        ));
    }

    @GetMapping("/orders")
    public ResponseEntity<Map<String, Object>> listOrders(@RequestParam(required = false) String risk) {
        List<OrderEntity> all = orderRepository.findAll();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (OrderEntity o : all) {
            var dec = decisionRepository.findTopByOrderIdOrderByCreatedAtDesc(o.getId()).orElse(null);
            if (risk != null && !risk.isBlank() && (dec == null || !risk.equalsIgnoreCase(dec.getRiskBand()))) {
                continue;
            }
            var act = actionRepository.findTopByOrderIdOrderByCreatedAtDesc(o.getId()).orElse(null);
            boolean holdout = holdoutRepository.findByOrderId(o.getId()).map(HoldoutAssignmentEntity::isHoldout).orElse(false);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", o.getId());
            item.put("external_order_id", o.getExternalOrderId());
            item.put("state", o.getState());
            item.put("cod_amount", o.getCodAmount());
            item.put("pincode", o.getPincode());
            item.put("risk_band", dec != null ? dec.getRiskBand() : "unknown");
            item.put("risk_probability", dec != null ? dec.getRiskProbability() : null);
            item.put("recommended_action", dec != null ? dec.getRecommendedAction() : "ship");
            item.put("reasons_json", dec != null ? dec.getReasonsJson() : "[]");
            item.put("action_id", act != null ? act.getId() : null);
            item.put("action_status", act != null ? act.getStatus() : "NONE");
            item.put("is_holdout", holdout);
            rows.add(item);
        }
        return ResponseEntity.ok(Map.of("count", rows.size(), "orders", rows));
    }

    @GetMapping("/orders/{id}/decision")
    public ResponseEntity<Map<String, Object>> getDecision(@PathVariable UUID id) {
        var orderOpt = orderRepository.findById(id);
        if (orderOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "order_not_found"));
        }
        var dec = decisionRepository.findTopByOrderIdOrderByCreatedAtDesc(id).orElse(null);
        boolean holdout = holdoutRepository.findByOrderId(id).map(HoldoutAssignmentEntity::isHoldout).orElse(false);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("order_id", id);
        out.put("external_order_id", orderOpt.get().getExternalOrderId());
        out.put("state", orderOpt.get().getState());
        out.put("is_holdout", holdout);
        out.put("decision", dec);
        return ResponseEntity.ok(out);
    }

    @PostMapping("/actions/{id}/approve")
    public ResponseEntity<Map<String, Object>> approveAction(@PathVariable UUID id) {
        return updateActionStatus(id, "APPROVED");
    }

    @PostMapping("/actions/{id}/reject")
    public ResponseEntity<Map<String, Object>> rejectAction(@PathVariable UUID id) {
        return updateActionStatus(id, "REJECTED");
    }

    private ResponseEntity<Map<String, Object>> updateActionStatus(UUID id, String status) {
        var opt = actionRepository.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "action_not_found"));
        }
        ActionEntity action = opt.get();
        action.setStatus(status);
        action.setUpdatedAt(Instant.now());
        actionRepository.save(action);
        return ResponseEntity.ok(Map.of("action_id", id, "status", status));
    }

    @GetMapping("/reports/weekly")
    public ResponseEntity<Map<String, Object>> weeklyReport() {
        List<OrderEntity> all = orderRepository.findAll();
        long total = all.size();
        long holdoutCount = holdoutRepository.countByIsHoldoutTrue();
        long rtoTotal = all.stream().filter(o -> "RTO".equals(o.getState())).count();
        return ResponseEntity.ok(Map.of(
            "total_orders", total,
            "holdout_orders", holdoutCount,
            "rto_orders", rtoTotal,
            "rto_rate", total > 0 ? (double) rtoTotal / total : 0.0
        ));
    }

    @PutMapping("/stores/{id}/policy")
    public ResponseEntity<Map<String, Object>> updatePolicy(@PathVariable UUID id, @RequestBody Map<String, Object> policy) {
        var opt = storeRepository.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "store_not_found"));
        }
        StoreEntity store = opt.get();
        if (policy.get("trust_dial") instanceof String td) {
            store.setTrustDial(td);
        }
        if (policy.get("kill_switch") instanceof Boolean ks) {
            store.setKillSwitch(ks);
        }
        if (policy.get("discount_cap_pct") instanceof Number cap) {
            store.setDiscountCapPct(BigDecimal.valueOf(cap.doubleValue()));
        }
        if (policy.get("max_messages_per_customer") instanceof Number mm) {
            store.setMaxMessagesPerCustomer(mm.intValue());
        }
        storeRepository.save(store);
        return ResponseEntity.ok(Map.of(
            "store_id", store.getId(),
            "trust_dial", store.getTrustDial(),
            "kill_switch", store.isKillSwitch(),
            "discount_cap_pct", store.getDiscountCapPct(),
            "max_messages_per_customer", store.getMaxMessagesPerCustomer()
        ));
    }
}
