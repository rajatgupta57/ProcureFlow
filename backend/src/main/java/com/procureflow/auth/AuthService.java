package com.procureflow.auth;

import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import java.util.Locale;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final EmployeeRepository employees;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwt;
    public AuthService(EmployeeRepository employees, PasswordEncoder passwordEncoder, JwtService jwt) {
        this.employees = employees; this.passwordEncoder = passwordEncoder; this.jwt = jwt;
    }
    public AuthController.LoginResponse login(AuthController.LoginRequest request) {
        Employee employee = employees.findByEmailIgnoreCase(request.email().trim().toLowerCase(Locale.ROOT))
                .filter(Employee::isActive)
                .filter(user -> passwordEncoder.matches(request.password(), user.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        return new AuthController.LoginResponse(jwt.issue(employee), "Bearer", jwt.expirySeconds());
    }
}
