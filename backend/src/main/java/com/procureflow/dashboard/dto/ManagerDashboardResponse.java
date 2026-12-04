package com.procureflow.dashboard.dto;

import com.procureflow.managerapproval.ApprovalDecision;
import com.procureflow.managerapproval.ApprovalDecisionType;
import com.procureflow.purchaserequest.PurchaseRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ManagerDashboardResponse(
        long pendingApprovalCount,
        long totalDecisions,
        Map<ApprovalDecisionType, Long> decisionCountsByType,
        List<PendingApprovalSummary> pendingRequests,
        List<RecentDecisionSummary> recentDecisions,
        long teamOpenDiscrepancyCount
) {
    public ManagerDashboardResponse(
            long pendingApprovalCount,
            long totalDecisions,
            Map<ApprovalDecisionType, Long> decisionCountsByType,
            List<PendingApprovalSummary> pendingRequests,
            List<RecentDecisionSummary> recentDecisions) {
        this(pendingApprovalCount, totalDecisions, decisionCountsByType, pendingRequests, recentDecisions, 0L);
    }
    public record PendingApprovalSummary(
            UUID requestId,
            String requestNumber,
            String title,
            String requestedByName,
            String vendorName,
            BigDecimal estimatedAmount,
            LocalDate requiredDate,
            Instant createdAt
    ) {
        public static PendingApprovalSummary from(PurchaseRequest request) {
            return new PendingApprovalSummary(
                    request.getId(),
                    request.getRequestNumber(),
                    request.getTitle(),
                    request.getRequestedByName(),
                    request.getVendorName(),
                    request.getEstimatedAmount(),
                    request.getRequiredDate(),
                    request.getCreatedAt()
            );
        }
    }

    public record RecentDecisionSummary(
            UUID decisionId,
            UUID purchaseRequestId,
            String requestNumber,
            ApprovalDecisionType decision,
            String reason,
            Instant decidedAt
    ) {
        public static RecentDecisionSummary from(ApprovalDecision decision) {
            return new RecentDecisionSummary(
                    decision.getId(),
                    decision.getPurchaseRequestId(),
                    decision.getRequestNumber(),
                    decision.getDecision(),
                    decision.getReason(),
                    decision.getDecidedAt()
            );
        }
    }
}
