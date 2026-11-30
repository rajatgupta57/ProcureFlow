package com.procureflow.auth;

import com.procureflow.employee.EmployeeRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final EmployeeRepository employees;
    public JwtAuthenticationFilter(JwtService jwt, EmployeeRepository employees) { this.jwt = jwt; this.employees = employees; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            AuthPrincipal tokenPrincipal = jwt.validate(header.substring(7));
            if (tokenPrincipal != null) employees.findById(tokenPrincipal.id()).filter(user -> user.isActive())
                    .ifPresent(user -> {
                        AuthPrincipal principal = new AuthPrincipal(user.getId(), user.getEmail(), user.getRole().name());
                        var authentication = new UsernamePasswordAuthenticationToken(principal, null,
                                java.util.List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
        }
        chain.doFilter(request, response);
    }
}
