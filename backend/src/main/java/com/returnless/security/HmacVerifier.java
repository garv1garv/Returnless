package com.returnless.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

public final class HmacVerifier {
    private static final String HMAC_SHA256 = "HmacSHA256";

    private HmacVerifier() {}

    public static String computeBase64(byte[] rawBody, String secret) {
        return Base64.getEncoder().encodeToString(computeBytes(rawBody, secret));
    }

    public static String computeHex(byte[] rawBody, String secret) {
        return HexFormat.of().formatHex(computeBytes(rawBody, secret));
    }

    public static byte[] computeBytes(byte[] rawBody, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            return mac.doFinal(rawBody);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }

    public static boolean verifyBase64(byte[] rawBody, String secret, String providedSignature) {
        if (providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        byte[] expected = computeBase64(rawBody, secret).getBytes(StandardCharsets.UTF_8);
        byte[] actual = providedSignature.trim().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    public static boolean verifyHex(byte[] rawBody, String secret, String providedSignature) {
        if (providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        String normalized = providedSignature.trim().toLowerCase();
        if (normalized.startsWith("sha256=")) {
            normalized = normalized.substring("sha256=".length());
        }
        byte[] expected = computeHex(rawBody, secret).getBytes(StandardCharsets.UTF_8);
        byte[] actual = normalized.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    public static boolean isTimestampFresh(Instant eventTimestamp, Instant now, Duration tolerance) {
        if (eventTimestamp == null) {
            return false;
        }
        Duration delta = Duration.between(eventTimestamp, now).abs();
        return delta.compareTo(tolerance) <= 0;
    }
}
