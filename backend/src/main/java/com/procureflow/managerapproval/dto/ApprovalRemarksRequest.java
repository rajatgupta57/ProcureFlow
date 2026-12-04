package com.procureflow.managerapproval.dto;

import jakarta.validation.constraints.Size;

public record ApprovalRemarksRequest(@Size(max = 2000) String reason) { }
