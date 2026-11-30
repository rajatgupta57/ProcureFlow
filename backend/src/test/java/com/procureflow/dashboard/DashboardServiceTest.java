package com.procureflow.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.procureflow.audit.AuditEventRepository;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.InvoicePaymentStatus;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.managerapproval.ApprovalDecisionRepository;
import com.procureflow.managerapproval.ApprovalDecisionType;
import com.procureflow.payment.PaymentRepository;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.vendor.VendorRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {
    @Mock private PurchaseRequestRepository purchaseRequests;
    @Mock private ApprovalDecisionRepository approvalDecisions;
    @Mock private PurchaseOrderRepository purchaseOrders;
    @Mock private InvoiceRepository invoices;
    @Mock private PaymentRepository payments;
    @Mock private VendorRepository vendors;
    @Mock private EmployeeRepository employees;
    @Mock private AuditEventRepository auditEvents;

    @InjectMocks private DashboardService service;

    @Test
    void emptyDatasetsReturnZeroCountsAndZeroAmounts() {
        UUID employeeId = UUID.randomUUID();
        when(purchaseRequests.countByRequestedByGroupedByStatus(eq(employeeId), any(), any())).thenReturn(List.of());
        when(purchaseRequests.sumEstimatedAmountByRequestedBy(eq(employeeId), any(), any())).thenReturn(BigDecimal.ZERO);
        when(purchaseRequests.findRecentByRequestedBy(eq(employeeId), any(), any(), any())).thenReturn(List.of());
        when(auditEvents.findRecentEmployeePurchaseRequestActivity(eq(employeeId), any(), any(), any())).thenReturn(List.of());

        var emp = service.getEmployeeDashboard(employeeId, null, null, 5);
        assertEquals(0L, emp.totalRequests());
        assertEquals(BigDecimal.ZERO, emp.totalEstimatedAmount());
        assertEquals(PurchaseRequestStatus.values().length, emp.countsByStatus().size());
        assertTrue(emp.countsByStatus().values().stream().allMatch(v -> v == 0L));
        assertTrue(emp.recentRequests().isEmpty());
        assertTrue(emp.recentActivity().isEmpty());

        when(purchaseOrders.countGroupedByStatus(any(), any())).thenReturn(List.of());
        when(purchaseOrders.sumOrderedAmountExcludingCancelled(any(), any())).thenReturn(BigDecimal.ZERO);
        when(invoices.countGroupedByStatus(any(), any())).thenReturn(List.of());
        when(invoices.countGroupedByPaymentStatus(any(), any())).thenReturn(List.of());
        when(payments.countRecordedPayments(any(), any())).thenReturn(0L);
        when(payments.sumRecordedPayments(any(), any())).thenReturn(BigDecimal.ZERO);
        when(invoices.countVerifiedPendingPayment(any(), any())).thenReturn(0L);
        when(invoices.sumVerifiedAmount(any(), any())).thenReturn(BigDecimal.ZERO);
        when(payments.sumRecordedPaymentsForVerifiedInvoices(any(), any())).thenReturn(BigDecimal.ZERO);
        when(payments.sumRecordedPaymentsByVendor(any(), any())).thenReturn(List.of());
        when(purchaseOrders.summarizeSpendByVendor(any(), any(), any())).thenReturn(List.of());
        when(invoices.findRecentPendingPaymentInvoices(any(), any(), any())).thenReturn(List.of());

        var fin = service.getFinanceDashboard(null, null, 5);
        assertEquals(0L, fin.purchaseOrders().totalCount());
        assertEquals(BigDecimal.ZERO, fin.purchaseOrders().totalOrderedAmount());
        assertEquals(BigDecimal.ZERO, fin.payments().outstandingPayableAmount());
        assertEquals(InvoiceStatus.values().length, fin.invoices().countsByStatus().size());
        assertEquals(InvoicePaymentStatus.values().length, fin.invoices().countsByPaymentStatus().size());
        assertTrue(fin.spendByVendor().isEmpty());
    }

    @Test
    void financeDashboardComputesSpendByVendorAndOutstandingPayable() {
        UUID vendorA = UUID.randomUUID();
        UUID vendorB = UUID.randomUUID();
        when(purchaseOrders.countGroupedByStatus(any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{PurchaseOrderStatus.SENT, 2L},
                new Object[]{PurchaseOrderStatus.CANCELLED, 1L}));
        when(purchaseOrders.sumOrderedAmountExcludingCancelled(any(), any())).thenReturn(new BigDecimal("1500.00"));
        when(invoices.countGroupedByStatus(any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{InvoiceStatus.VERIFIED, 2L}));
        when(invoices.countGroupedByPaymentStatus(any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{InvoicePaymentStatus.PARTIALLY_PAID, 1L},
                new Object[]{InvoicePaymentStatus.PENDING, 1L}));
        when(payments.countRecordedPayments(any(), any())).thenReturn(1L);
        when(payments.sumRecordedPayments(any(), any())).thenReturn(new BigDecimal("400.00"));
        when(invoices.countVerifiedPendingPayment(any(), any())).thenReturn(2L);
        when(invoices.sumVerifiedAmount(any(), any())).thenReturn(new BigDecimal("1200.00"));
        when(payments.sumRecordedPaymentsForVerifiedInvoices(any(), any())).thenReturn(new BigDecimal("400.00"));
        when(payments.sumRecordedPaymentsByVendor(any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{vendorA, new BigDecimal("400.00")}));
        when(purchaseOrders.summarizeSpendByVendor(any(), any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{vendorA, "Alpha", 1L, new BigDecimal("1000.00")},
                new Object[]{vendorB, "Beta", 1L, new BigDecimal("500.00")}));
        when(invoices.findRecentPendingPaymentInvoices(any(), any(), any())).thenReturn(List.of());

        var result = service.getFinanceDashboard(null, null, 5);
        assertEquals(3L, result.purchaseOrders().totalCount());
        assertEquals(new BigDecimal("1500.00"), result.purchaseOrders().totalOrderedAmount());
        assertEquals(new BigDecimal("800.00"), result.payments().outstandingPayableAmount());
        assertEquals(2, result.spendByVendor().size());
        assertEquals(new BigDecimal("400.00"), result.spendByVendor().get(0).totalPaidAmount());
        assertEquals(BigDecimal.ZERO, result.spendByVendor().get(1).totalPaidAmount());
    }

    @Test
    void rejectsInvalidDateRangeAndInvalidLimit() {
        UUID userId = UUID.randomUUID();
        LocalDate from = LocalDate.of(2026, 5, 10);
        LocalDate to = LocalDate.of(2026, 5, 1);

        assertThrows(DashboardQueryException.class, () -> service.getEmployeeDashboard(userId, from, to, 5));
        assertThrows(DashboardQueryException.class, () -> service.getManagerDashboard(userId, null, null, 0));
        assertThrows(DashboardQueryException.class, () -> service.getFinanceDashboard(null, null, 21));
        assertThrows(DashboardQueryException.class, () -> service.getAuditorDashboard(null, null, 51));
        assertThrows(DashboardQueryException.class, () -> service.getAdminDashboard(null, null, 51));
    }

    @Test
    void managerAndAdminInitAllEnumKeys() {
        UUID managerId = UUID.randomUUID();
        when(purchaseRequests.countByAssignedManagerAndStatus(eq(managerId), eq(PurchaseRequestStatus.PENDING_APPROVAL), any(), any()))
                .thenReturn(1L);
        when(approvalDecisions.countByManagerGroupedByDecision(eq(managerId), any(), any())).thenReturn(List.of());
        when(purchaseRequests.findRecentByAssignedManagerAndStatus(eq(managerId), eq(PurchaseRequestStatus.PENDING_APPROVAL), any(), any(), any()))
                .thenReturn(List.of());
        when(approvalDecisions.findRecentByManager(eq(managerId), any(), any(), any())).thenReturn(List.of());

        var mgr = service.getManagerDashboard(managerId, null, null, 5);
        assertEquals(1L, mgr.pendingApprovalCount());
        assertEquals(ApprovalDecisionType.values().length, mgr.decisionCountsByType().size());

        when(employees.countByActiveTrue()).thenReturn(2L);
        when(employees.countByActiveFalse()).thenReturn(1L);
        when(employees.countGroupedByRole()).thenReturn(List.<Object[]>of(new Object[]{EmployeeRole.ADMIN, 1L}));
        when(vendors.countByIsActiveTrue()).thenReturn(0L);
        when(vendors.countByIsActiveFalse()).thenReturn(0L);
        when(purchaseRequests.countGroupedByStatus(any(), any())).thenReturn(List.of());
        when(purchaseRequests.sumEstimatedAmount(any(), any())).thenReturn(BigDecimal.ZERO);
        when(purchaseOrders.countGroupedByStatus(any(), any())).thenReturn(List.of());
        when(purchaseOrders.sumOrderedAmountExcludingCancelled(any(), any())).thenReturn(BigDecimal.ZERO);
        when(invoices.countGroupedByStatus(any(), any())).thenReturn(List.of());
        when(invoices.countGroupedByPaymentStatus(any(), any())).thenReturn(List.of());
        when(payments.countRecordedPayments(any(), any())).thenReturn(0L);
        when(payments.sumRecordedPayments(any(), any())).thenReturn(BigDecimal.ZERO);
        when(invoices.sumVerifiedAmount(any(), any())).thenReturn(BigDecimal.ZERO);
        when(payments.sumRecordedPaymentsForVerifiedInvoices(any(), any())).thenReturn(BigDecimal.ZERO);
        when(auditEvents.findRecentEvents(any(), any(), any())).thenReturn(List.of());

        var admin = service.getAdminDashboard(null, null, 10);
        assertEquals(3L, admin.employees().totalUsers());
        assertEquals(EmployeeRole.values().length, admin.employees().countsByRole().size());
        assertEquals(1L, admin.employees().countsByRole().get(EmployeeRole.ADMIN));
    }
}
