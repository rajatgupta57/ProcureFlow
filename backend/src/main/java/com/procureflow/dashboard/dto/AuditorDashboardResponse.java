package com.procureflow.dashboard.dto;

import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record AuditorDashboardResponse(
        ProcurementOverview procurementOverview,
        AuditSummary auditSummary,
        List<AuditEventResponse> recentAuditEvents,
        DiscrepancySummary discrepancies,
        List<MonthlyExpenditurePoint> monthlyExpenditure
) {
    public AuditorDashboardResponse(
            ProcurementOverview procurementOverview,
            AuditSummary auditSummary,
            List<AuditEventResponse> recentAuditEvents) {
        this(procurementOverview, auditSummary, recentAuditEvents, null, List.of());
    }
    public record ProcurementOverview(
            long totalPurchaseRequests,
            Map<PurchaseRequestStatus, Long> purchaseRequestCountsByStatus,
            long totalPurchaseOrders,
            Map<PurchaseOrderStatus, Long> purchaseOrderCountsByStatus,
            long totalInvoices,
            Map<InvoiceStatus, Long> invoiceCountsByStatus,
            BigDecimal totalOrderedAmount,
            BigDecimal totalRecordedPayments
    ) { }

    public record AuditSummary(
            long totalEvents,
            Map<String, Long> countsByAction,
            Map<String, Long> countsByEntityType
    ) { }
}
