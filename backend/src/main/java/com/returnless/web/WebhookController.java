package com.returnless.web;

import com.returnless.ingestion.WebhookIngestionService;
import com.returnless.security.HmacVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/webhooks")
public class WebhookController {

    private static final int MAX_WEBHOOK_BYTES = 256 * 1024;

    private final WebhookIngestionService ingestionService;
    private final String shopifySecret;
    private final String courierSecret;
    private final String whatsappSecret;
    private final String whatsappVerifyToken;
    private final String razorpaySecret;
    private final Duration timestampTolerance;

    public WebhookController(WebhookIngestionService ingestionService,
                             @Value("${returnless.secrets.shopify}") String shopifySecret,
                             @Value("${returnless.secrets.courier}") String courierSecret,
                             @Value("${returnless.secrets.whatsapp}") String whatsappSecret,
                             @Value("${returnless.secrets.whatsapp-verify-token}") String whatsappVerifyToken,
                             @Value("${returnless.secrets.razorpay}") String razorpaySecret,
                             @Value("${returnless.webhook-timestamp-tolerance-seconds:300}") long toleranceSeconds) {
        this.ingestionService = ingestionService;
        this.shopifySecret = shopifySecret;
        this.courierSecret = courierSecret;
        this.whatsappSecret = whatsappSecret;
        this.whatsappVerifyToken = whatsappVerifyToken;
        this.razorpaySecret = razorpaySecret;
        this.timestampTolerance = Duration.ofSeconds(toleranceSeconds);
    }

    @PostMapping("/shopify/{storeId}")
    public ResponseEntity<Map<String, Object>> shopifyWebhook(
            @PathVariable UUID storeId,
            @RequestHeader(value = "X-Shopify-Hmac-Sha256", required = false) String hmac,
            @RequestHeader(value = "X-Shopify-Webhook-Id", required = false) String webhookId,
            @RequestHeader(value = "X-Shopify-Topic", defaultValue = "unknown") String topic,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestampHeader,
            @RequestBody byte[] rawBody) {

        if (rawBody.length > MAX_WEBHOOK_BYTES) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of("error", "payload_too_large"));
        }
        if (!HmacVerifier.verifyBase64(rawBody, shopifySecret, hmac)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid_signature"));
        }
        Instant ts = parseTimestamp(timestampHeader);
        if (ts == null || !HmacVerifier.isTimestampFresh(ts, Instant.now(), timestampTolerance)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "stale_or_missing_timestamp"));
        }
        if (webhookId == null || webhookId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "missing_webhook_id"));
        }

        var result = ingestionService.ingest(
            storeId, "shopify", topic, webhookId,
            new String(rawBody, StandardCharsets.UTF_8), null, ts
        );
        return ResponseEntity.ok(Map.of("accepted", result.accepted(), "duplicate", result.duplicate()));
    }

    @PostMapping("/courier/{vendor}/{storeId}")
    public ResponseEntity<Map<String, Object>> courierWebhook(
            @PathVariable String vendor,
            @PathVariable UUID storeId,
            @RequestHeader(value = "X-Courier-Signature", required = false) String signature,
            @RequestHeader(value = "X-Courier-Event-Id", required = false) String eventId,
            @RequestHeader(value = "X-Courier-Event-Type", defaultValue = "status_update") String eventType,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestampHeader,
            @RequestBody byte[] rawBody) {

        if (!HmacVerifier.verifyHex(rawBody, courierSecret, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid_signature"));
        }
        Instant ts = parseTimestamp(timestampHeader);
        if (ts == null || !HmacVerifier.isTimestampFresh(ts, Instant.now(), timestampTolerance)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "stale_or_missing_timestamp"));
        }
        if (eventId == null || eventId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "missing_event_id"));
        }

        var result = ingestionService.ingest(
            storeId, "courier:" + vendor, eventType, eventId,
            new String(rawBody, StandardCharsets.UTF_8), null, ts
        );
        return ResponseEntity.ok(Map.of("accepted", result.accepted(), "duplicate", result.duplicate()));
    }

    @GetMapping("/whatsapp/{storeId}")
    public ResponseEntity<String> whatsappVerify(
            @PathVariable UUID storeId,
            @RequestParam(name = "hub.mode", required = false) String mode,
            @RequestParam(name = "hub.verify_token", required = false) String token,
            @RequestParam(name = "hub.challenge", required = false) String challenge) {
        if ("subscribe".equals(mode) && whatsappVerifyToken.equals(token)) {
            return ResponseEntity.ok(challenge != null ? challenge : "");
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("forbidden");
    }

    @PostMapping("/whatsapp/{storeId}")
    public ResponseEntity<Map<String, Object>> whatsappWebhook(
            @PathVariable UUID storeId,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestHeader(value = "X-WhatsApp-Event-Id", required = false) String eventId,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestampHeader,
            @RequestBody byte[] rawBody) {

        if (!HmacVerifier.verifyHex(rawBody, whatsappSecret, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid_signature"));
        }
        Instant ts = parseTimestamp(timestampHeader);
        if (ts == null || !HmacVerifier.isTimestampFresh(ts, Instant.now(), timestampTolerance)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "stale_or_missing_timestamp"));
        }
        String key = (eventId != null && !eventId.isBlank()) ? eventId : HmacVerifier.computeHex(rawBody, whatsappSecret);
        var result = ingestionService.ingest(
            storeId, "whatsapp", "message_event", key,
            new String(rawBody, StandardCharsets.UTF_8), null, ts
        );
        return ResponseEntity.ok(Map.of("accepted", result.accepted(), "duplicate", result.duplicate()));
    }

    @PostMapping("/razorpay/{storeId}")
    public ResponseEntity<Map<String, Object>> razorpayWebhook(
            @PathVariable UUID storeId,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestampHeader,
            @RequestBody byte[] rawBody) {

        if (!HmacVerifier.verifyHex(rawBody, razorpaySecret, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid_signature"));
        }
        Instant ts = parseTimestamp(timestampHeader);
        if (ts == null || !HmacVerifier.isTimestampFresh(ts, Instant.now(), timestampTolerance)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "stale_or_missing_timestamp"));
        }
        String key = (eventId != null && !eventId.isBlank()) ? eventId : HmacVerifier.computeHex(rawBody, razorpaySecret);
        var result = ingestionService.ingest(
            storeId, "razorpay", "payment_event", key,
            new String(rawBody, StandardCharsets.UTF_8), null, ts
        );
        return ResponseEntity.ok(Map.of("accepted", result.accepted(), "duplicate", result.duplicate()));
    }

    private Instant parseTimestamp(String header) {
        if (header == null || header.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.ofEpochSecond(Long.parseLong(header.trim()));
        } catch (NumberFormatException e) {
            try {
                return Instant.parse(header.trim());
            } catch (Exception ignored) {
                return null;
            }
        }
    }
}
