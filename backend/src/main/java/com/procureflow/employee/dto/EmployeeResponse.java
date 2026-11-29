package com.procureflow.employee.dto;

import com.procureflow.employee.Employee;
import java.time.Instant;
import java.util.UUID;

public record EmployeeResponse(UUID id, String fullName, String email, UUID managerId,
        boolean active, Instant createdAt, Instant updatedAt) {
    public static EmployeeResponse from(Employee employee) {
        return new EmployeeResponse(employee.getId(), employee.getFullName(), employee.getEmail(),
                employee.getManagerId(), employee.isActive(), employee.getCreatedAt(), employee.getUpdatedAt());
    }
}
