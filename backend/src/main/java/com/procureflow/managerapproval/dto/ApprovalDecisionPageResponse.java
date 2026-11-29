package com.procureflow.managerapproval.dto;

import java.util.List;

public record ApprovalDecisionPageResponse(List<ApprovalDecisionResponse> content, int page,
        int size, long totalElements, int totalPages, boolean last) { }
