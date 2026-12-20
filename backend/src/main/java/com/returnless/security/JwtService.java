package com.returnless.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

@Service
public class JwtService {
    private static final String HMAC = "HmacSHA256";
    private final byte[] secretBytes;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtService(@Value("${returnless.secret-encryption-key}") String base64Key) {
        this.secretBytes = Base64.getDecoder().decode(base64Key);
    }

    public String issueToken(String email, UUID storeId, String role) {
        try {
            String header = b64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            long exp = Instant.now().plusSeconds(86400).getEpochSecond();
            String payloadJson = objectMapper.writeValueAsString(Map.of(
                "sub", email,
                "store_id", storeId.toString(),
                "role", role != null ? role : "SELLER",
                "exp", exp
            ));
            String payload = b64Url(payloadJson.getBytes(StandardCharsets.UTF_8));
            String sig = sign(header + "." + payload);
            return header + "." + payload + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to issue JWT", e);
        }
    }

    public Map<String, Object> verifyAndDecode(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) return null;
            String expectedSig = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expectedSig.getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) {
                return null;
            }
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            @SuppressWarnings("unchecked")
            Map<String, Object> claims = objectMapper.readValue(decoded, Map.class);
            long exp = ((Number) claims.get("exp")).longValue();
            if (Instant.now().getEpochSecond() > exp) return null;
            return claims;
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String data) throws Exception {
        Mac mac = Mac.getInstance(HMAC);
        mac.init(new SecretKeySpec(secretBytes, HMAC));
        return b64Url(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    private String b64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
