package com.procureflow.employee.dto;

import com.procureflow.employee.EmployeeRole;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleRequest(@NotNull EmployeeRole role) { }
