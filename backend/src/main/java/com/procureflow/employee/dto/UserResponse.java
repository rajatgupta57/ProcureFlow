package com.procureflow.employee.dto;

import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRole;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String fullName, String email, EmployeeRole role, UUID managerId,
        boolean active, Instant createdAt, Instant updatedAt) {
    public static UserResponse from(Employee user) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole(),
                user.getManagerId(), user.isActive(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
