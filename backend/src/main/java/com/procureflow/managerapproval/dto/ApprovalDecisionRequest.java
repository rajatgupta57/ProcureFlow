package com.procureflow.managerapproval.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApprovalDecisionRequest(@NotBlank @Size(max = 2000) String reason) { }
