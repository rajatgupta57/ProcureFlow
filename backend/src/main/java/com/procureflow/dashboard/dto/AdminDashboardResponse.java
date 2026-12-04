package com.procureflow.dashboard.dto;

import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.InvoicePaymentStatus;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record AdminDashboardResponse(
        EmployeeSummary employees,
        VendorSummary vendors,
        PurchaseRequestSummary purchaseRequests,
        PurchaseOrderSummary purchaseOrders,
        InvoiceSummary invoices,
        PaymentSummary payments,
        List<AuditEventResponse> recentActivity,
        DiscrepancySummary discrepancies,
        List<MonthlyExpenditurePoint> monthlyExpenditure
) {
    public AdminDashboardResponse(
            EmployeeSummary employees,
            VendorSummary vendors,
            PurchaseRequestSummary purchaseRequests,
            PurchaseOrderSummary purchaseOrders,
            InvoiceSummary invoices,
            PaymentSummary payments,
            List<AuditEventResponse> recentActivity) {
        this(employees, vendors, purchaseRequests, purchaseOrders, invoices, payments, recentActivity, null, List.of());
    }
    public record EmployeeSummary(
            long totalUsers,
            long activeUsers,
            long inactiveUsers,
            Map<EmployeeRole, Long> countsByRole
    ) { }

    public record VendorSummary(
            long totalVendors,
            long activeVendors,
            long inactiveVendors
    ) { }

    public record PurchaseRequestSummary(
            long totalCount,
            Map<PurchaseRequestStatus, Long> countsByStatus,
            BigDecimal totalEstimatedAmount
    ) { }

    public record PurchaseOrderSummary(
            long totalCount,
            Map<PurchaseOrderStatus, Long> countsByStatus,
            BigDecimal totalOrderedAmount
    ) { }

    public record InvoiceSummary(
            long totalCount,
            Map<InvoiceStatus, Long> countsByStatus,
            Map<InvoicePaymentStatus, Long> countsByPaymentStatus
    ) { }

    public record PaymentSummary(
            long recordedCount,
            BigDecimal totalRecordedAmount,
            BigDecimal outstandingPayableAmount
    ) { }
}
