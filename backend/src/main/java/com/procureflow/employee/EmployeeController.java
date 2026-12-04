package com.procureflow.employee;

import com.procureflow.auth.AuthPrincipal;
import com.procureflow.employee.dto.EmployeeRequest;
import com.procureflow.employee.dto.EmployeeResponse;
import com.procureflow.employee.dto.EmployeeUpdateRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/employees")
public class EmployeeController {
    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) { this.employeeService = employeeService; }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EmployeeResponse> create(
            @AuthenticationPrincipal AuthPrincipal actor,
            @Valid @RequestBody EmployeeRequest request) {
        EmployeeResponse response = employeeService.create(actor != null ? actor.id() : null, request);
        return ResponseEntity.created(URI.create("/api/v1/employees/" + response.id())).body(response);
    }

    @GetMapping @PreAuthorize("hasRole('ADMIN')")
    public List<EmployeeResponse> listActive() { return employeeService.listActive(); }

    @GetMapping("/{id}") @PreAuthorize("hasRole('ADMIN')")
    public EmployeeResponse getById(@PathVariable UUID id) { return employeeService.getById(id); }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public EmployeeResponse update(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id,
            @Valid @RequestBody EmployeeUpdateRequest request) {
        return employeeService.update(actor != null ? actor.id() : null, id, request);
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public EmployeeResponse deactivate(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id) {
        return employeeService.deactivate(actor != null ? actor.id() : null, id);
    }
}
