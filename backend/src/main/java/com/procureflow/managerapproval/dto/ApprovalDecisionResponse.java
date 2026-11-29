package com.procureflow.managerapproval.dto;

import com.procureflow.managerapproval.ApprovalDecision;
import com.procureflow.managerapproval.ApprovalDecisionType;
import java.time.Instant;
import java.util.UUID;

public record ApprovalDecisionResponse(UUID id, UUID purchaseRequestId, String requestNumber,
        UUID managerId, ApprovalDecisionType decision, String reason, Instant decidedAt) {
    public static ApprovalDecisionResponse from(ApprovalDecision decision) {
        return new ApprovalDecisionResponse(decision.getId(), decision.getPurchaseRequestId(),
                decision.getRequestNumber(), decision.getManagerId(), decision.getDecision(),
                decision.getReason(), decision.getDecidedAt());
    }
}
