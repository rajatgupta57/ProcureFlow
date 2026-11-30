package com.procureflow.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.employee.Employee;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtService {
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private final byte[] secret;
    private final long expirySeconds;
    private final ObjectMapper mapper;
    public JwtService(@Value("${procureflow.security.jwt-secret:}") String secret,
            @Value("${procureflow.security.access-token-ttl-seconds:900}") long expirySeconds, ObjectMapper mapper) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32)
            throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes");
        if (expirySeconds < 60 || expirySeconds > 86400) throw new IllegalStateException("JWT access token TTL must be 60..86400 seconds");
        this.secret = secret.getBytes(StandardCharsets.UTF_8); this.expirySeconds = expirySeconds; this.mapper = mapper;
    }
    public long expirySeconds() { return expirySeconds; }
    public String issue(Employee user) {
        try {
            long now = Instant.now().getEpochSecond();
            String header = encode(mapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
            String payload = encode(mapper.writeValueAsBytes(Map.of("sub", user.getId().toString(), "email", user.getEmail(),
                    "role", user.getRole().name(), "iat", now, "exp", now + expirySeconds)));
            String content = header + "." + payload;
            return content + "." + ENCODER.encodeToString(sign(content));
        } catch (Exception ex) { throw new IllegalStateException("Could not issue access token", ex); }
    }
    public AuthPrincipal validate(String token) {
        try {
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3) return null;
            Map<?, ?> header = mapper.readValue(DECODER.decode(parts[0]), Map.class);
            if (!"HS256".equals(header.get("alg")) || !"JWT".equals(header.get("typ"))) return null;
            byte[] provided = DECODER.decode(parts[2]);
            if (!MessageDigest.isEqual(sign(parts[0] + "." + parts[1]), provided)) return null;
            Map<?, ?> claims = mapper.readValue(DECODER.decode(parts[1]), Map.class);
            long expiration = ((Number) claims.get("exp")).longValue();
            if (Instant.now().getEpochSecond() >= expiration) return null;
            return new AuthPrincipal(java.util.UUID.fromString((String) claims.get("sub")), (String) claims.get("email"), (String) claims.get("role"));
        } catch (Exception ex) { return null; }
    }
    private String encode(byte[] value) { return ENCODER.encodeToString(value); }
    private byte[] sign(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return mac.doFinal(value.getBytes(StandardCharsets.US_ASCII));
    }
}
