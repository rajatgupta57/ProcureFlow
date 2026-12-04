package com.procureflow.dashboard.dto;

import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoicePaymentStatus;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record FinanceDashboardResponse(
        PurchaseOrderSummary purchaseOrders,
        InvoiceSummary invoices,
        PaymentSummary payments,
        List<VendorSpendSummary> spendByVendor,
        List<PendingPaymentInvoiceSummary> recentPendingPayments,
        DiscrepancySummary discrepancies,
        List<MonthlyExpenditurePoint> monthlyExpenditure
) {
    public FinanceDashboardResponse(
            PurchaseOrderSummary purchaseOrders,
            InvoiceSummary invoices,
            PaymentSummary payments,
            List<VendorSpendSummary> spendByVendor,
            List<PendingPaymentInvoiceSummary> recentPendingPayments) {
        this(purchaseOrders, invoices, payments, spendByVendor, recentPendingPayments, null, List.of());
    }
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
            long pendingInvoicesCount,
            BigDecimal totalVerifiedInvoiceAmount,
            BigDecimal outstandingPayableAmount
    ) { }

    public record VendorSpendSummary(
            UUID vendorId,
            String vendorName,
            long purchaseOrderCount,
            BigDecimal totalOrderedAmount,
            BigDecimal totalPaidAmount
    ) { }

    public record PendingPaymentInvoiceSummary(
            UUID invoiceId,
            String invoiceNumber,
            String vendorName,
            BigDecimal invoiceAmount,
            InvoicePaymentStatus paymentStatus,
            LocalDate dueDate
    ) {
        public static PendingPaymentInvoiceSummary from(Invoice invoice) {
            return new PendingPaymentInvoiceSummary(
                    invoice.getId(),
                    invoice.getInvoiceNumber(),
                    invoice.getVendorName(),
                    invoice.getInvoiceAmount(),
                    invoice.getPaymentStatus(),
                    invoice.getDueDate()
            );
        }
    }
}
