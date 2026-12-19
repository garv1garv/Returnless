package com.returnless.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1")
public class PublicApiController {

    @PostMapping("/stores/connect")
    public ResponseEntity<Map<String, Object>> connectStore(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(Map.of("status", "pending_oauth_phase2", "received", body));
    }

    @GetMapping("/orders")
    public ResponseEntity<Map<String, Object>> listOrders(@RequestParam(required = false) String risk) {
        return ResponseEntity.ok(Map.of("risk_filter", risk != null ? risk : "all", "orders", List.of()));
    }

    @GetMapping("/orders/{id}/decision")
    public ResponseEntity<Map<String, Object>> getDecision(@PathVariable String id) {
        return ResponseEntity.ok(Map.of("order_id", id, "status", "phase1_stub"));
    }

    @PostMapping("/actions/{id}/approve")
    public ResponseEntity<Map<String, Object>> approveAction(@PathVariable String id) {
        return ResponseEntity.ok(Map.of("action_id", id, "status", "APPROVED"));
    }

    @PostMapping("/actions/{id}/reject")
    public ResponseEntity<Map<String, Object>> rejectAction(@PathVariable String id) {
        return ResponseEntity.ok(Map.of("action_id", id, "status", "REJECTED"));
    }

    @GetMapping("/reports/weekly")
    public ResponseEntity<Map<String, Object>> weeklyReport() {
        return ResponseEntity.ok(Map.of("status", "TBD", "note", "Populated in Phase 2 from treated vs holdout data"));
    }

    @PutMapping("/stores/{id}/policy")
    public ResponseEntity<Map<String, Object>> updatePolicy(@PathVariable String id, @RequestBody Map<String, Object> policy) {
        return ResponseEntity.ok(Map.of("store_id", id, "updated", true, "policy", policy));
    }
}
