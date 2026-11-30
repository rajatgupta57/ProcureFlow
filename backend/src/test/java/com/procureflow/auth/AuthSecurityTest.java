package com.procureflow.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthSecurityTest {
    @Test
    void loginIssuesTokenForActiveUserAndRejectsWrongPassword() {
        EmployeeRepository repository = mock(EmployeeRepository.class);
        BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
        Employee user = new Employee(java.util.UUID.randomUUID(), "Finance User", "finance@example.test",
                passwords.encode("correct horse"), null);
        when(repository.findByEmailIgnoreCase("finance@example.test")).thenReturn(Optional.of(user));
        JwtService jwt = new JwtService(testSecret(), 900, new ObjectMapper());
        AuthService auth = new AuthService(repository, passwords, jwt);

        AuthController.LoginResponse response = auth.login(new AuthController.LoginRequest("FINANCE@example.test", "correct horse"));

        assertEquals("Bearer", response.tokenType());
        assertEquals(900, response.expiresInSeconds());
        assertEquals(user.getId(), jwt.validate(response.accessToken()).id());
        assertThrows(BadCredentialsException.class,
                () -> auth.login(new AuthController.LoginRequest("finance@example.test", "wrong")));
        verify(repository, times(2)).findByEmailIgnoreCase("finance@example.test");
    }

    @Test
    void jwtRejectsTamperingAndExpiredSignatures() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        String secret = testSecret();
        JwtService jwt = new JwtService(secret, 900, mapper);
        Employee user = new Employee(java.util.UUID.randomUUID(), "Manager", "manager@example.test", "hash", null);
        String valid = jwt.issue(user);
        assertNotNull(jwt.validate(valid));
        String[] parts = valid.split("\\.");
        assertNull(jwt.validate(parts[0] + "." + parts[1] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32])));
        assertNull(jwt.validate(signExpired(mapper, user, secret)));
    }

    private String signExpired(ObjectMapper mapper, Employee user, String secret) throws Exception {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String header = encoder.encodeToString(mapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
        String body = encoder.encodeToString(mapper.writeValueAsBytes(Map.of("sub", user.getId().toString(),
                "email", user.getEmail(), "role", EmployeeRole.EMPLOYEE.name(), "iat", Instant.now().getEpochSecond() - 120,
                "exp", Instant.now().getEpochSecond() - 60)));
        String signingInput = header + "." + body;
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return signingInput + "." + encoder.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII)));
    }
    private String testSecret() { return java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID(); }
}
