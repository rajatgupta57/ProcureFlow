package com.procureflow.dashboard.dto;

import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record EmployeeDashboardResponse(
        long totalRequests,
        Map<PurchaseRequestStatus, Long> countsByStatus,
        BigDecimal totalEstimatedAmount,
        List<RecentPurchaseRequestSummary> recentRequests,
        List<AuditEventResponse> recentActivity,
        long openDiscrepancyCount
) {
    public EmployeeDashboardResponse(
            long totalRequests,
            Map<PurchaseRequestStatus, Long> countsByStatus,
            BigDecimal totalEstimatedAmount,
            List<RecentPurchaseRequestSummary> recentRequests,
            List<AuditEventResponse> recentActivity) {
        this(totalRequests, countsByStatus, totalEstimatedAmount, recentRequests, recentActivity, 0L);
    }
    public record RecentPurchaseRequestSummary(
            UUID id,
            String requestNumber,
            String title,
            String vendorName,
            BigDecimal estimatedAmount,
            PurchaseRequestStatus status,
            LocalDate requiredDate,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static RecentPurchaseRequestSummary from(PurchaseRequest request) {
            return new RecentPurchaseRequestSummary(
                    request.getId(),
                    request.getRequestNumber(),
                    request.getTitle(),
                    request.getVendorName(),
                    request.getEstimatedAmount(),
                    request.getStatus(),
                    request.getRequiredDate(),
                    request.getCreatedAt(),
                    request.getUpdatedAt()
            );
        }
    }
}
