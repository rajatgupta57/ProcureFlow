package com.procureflow.employee;

import com.procureflow.auth.AuthPrincipal;
import com.procureflow.employee.dto.EmployeeUpdateRequest;
import com.procureflow.employee.dto.UpdateUserRoleRequest;
import com.procureflow.employee.dto.UserPageResponse;
import com.procureflow.employee.dto.UserProvisionRequest;
import com.procureflow.employee.dto.UserResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final EmployeeService employeeService;

    public UserController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public UserPageResponse list(
            @RequestParam(required = false) EmployeeRole role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return employeeService.listUsers(role, active, search, page, size);
    }

    @GetMapping("/managers/active")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> listActiveManagers() {
        return employeeService.listActiveManagers();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse getById(@PathVariable UUID id) {
        return employeeService.getUserById(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> create(
            @AuthenticationPrincipal AuthPrincipal actor,
            @Valid @RequestBody UserProvisionRequest request) {
        UserResponse response = employeeService.provisionUser(actor != null ? actor.id() : null, request);
        return ResponseEntity.created(URI.create("/api/v1/users/" + response.id())).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse updateProfile(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id,
            @Valid @RequestBody EmployeeUpdateRequest request) {
        return employeeService.updateUser(actor != null ? actor.id() : null, id, request);
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse updateRole(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRoleRequest request) {
        return employeeService.updateRole(actor != null ? actor.id() : null, id, request.role());
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse deactivate(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id) {
        return employeeService.deactivateUser(actor != null ? actor.id() : null, id);
    }

    @PatchMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse reactivate(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id) {
        return employeeService.reactivateUser(actor != null ? actor.id() : null, id);
    }
}
