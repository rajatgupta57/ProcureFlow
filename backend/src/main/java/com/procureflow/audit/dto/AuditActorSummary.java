package com.procureflow.audit.dto;

import com.procureflow.employee.EmployeeRole;
import java.util.UUID;

public record AuditActorSummary(
        UUID id,
        String fullName,
        String email,
        EmployeeRole role) { }
