package com.procureflow.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditEvent;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.audit.AuditService;
import com.procureflow.auth.JwtService;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.invoice.processing.InvoiceDiscrepancy;
import com.procureflow.invoice.processing.InvoiceDiscrepancyRepository;
import com.procureflow.managerapproval.ApprovalDecision;
import com.procureflow.managerapproval.ApprovalDecisionRepository;
import com.procureflow.managerapproval.ApprovalDecisionType;
import com.procureflow.payment.Payment;
import com.procureflow.payment.PaymentMethod;
import com.procureflow.payment.PaymentRepository;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardIntegrationTest {
    private static final String TEST_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @TempDir static Path tempStorage;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> TEST_SECRET);
    }

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private EmployeeRepository employees;
    @Autowired private VendorRepository vendors;
    @Autowired private PurchaseRequestRepository requests;
    @Autowired private ApprovalDecisionRepository decisions;
    @Autowired private PurchaseOrderRepository orders;
    @Autowired private InvoiceRepository invoices;
    @Autowired private PaymentRepository payments;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private AuditService audit;
    @Autowired private InvoiceDiscrepancyRepository discrepancies;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void dashboardsEnforceStrictRoleIsolationWithNoCrossRoleAccess() throws Exception {
        Employee employee = createUser("dash-emp", EmployeeRole.EMPLOYEE, null);
        Employee manager = createUser("dash-mgr", EmployeeRole.MANAGER, null);
        Employee finance = createUser("dash-fin", EmployeeRole.FINANCE, null);
        Employee auditor = createUser("dash-aud", EmployeeRole.AUDITOR, null);
        Employee admin = createUser("dash-adm", EmployeeRole.ADMIN, null);

        Map<String, Employee> roleToUser = Map.of(
                "/api/v1/dashboard/employee", employee,
                "/api/v1/dashboard/manager", manager,
                "/api/v1/dashboard/finance", finance,
                "/api/v1/dashboard/auditor", auditor,
                "/api/v1/dashboard/admin", admin);

        for (var entry : roleToUser.entrySet()) {
            String path = entry.getKey();
            Employee owner = entry.getValue();
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(auth(get(path), owner)).andExpect(status().isOk());
            for (Employee other : roleToUser.values()) {
                if (!other.getId().equals(owner.getId())) {
                    mvc.perform(auth(get(path), other)).andExpect(status().isForbidden());
                }
            }
        }
    }

    @Test
    void employeeDashboardScopesToOwnRequestsAndIncludesOtherActorsAuditActivityOnThoseRequests() throws Exception {
        Employee manager = createUser("emp-mgr", EmployeeRole.MANAGER, null);
        Employee employee = createUser("emp-owner", EmployeeRole.EMPLOYEE, manager.getId());
        Employee otherEmployee = createUser("emp-other", EmployeeRole.EMPLOYEE, manager.getId());
        Vendor vendor = createVendor();

        PurchaseRequest ownRequest = createRequest(employee, manager, vendor, new BigDecimal("250.00"));
        PurchaseRequest otherRequest = createRequest(otherEmployee, manager, vendor, new BigDecimal("999.00"));

        audit.record(employee.getId(), AuditAction.PURCHASE_REQUEST_CREATED, "PURCHASE_REQUEST", ownRequest.getId(), Map.of("title", "Own"));
        audit.record(manager.getId(), AuditAction.PURCHASE_REQUEST_APPROVED, "PURCHASE_REQUEST", ownRequest.getId(), Map.of("decision", "APPROVED"));
        audit.record(otherEmployee.getId(), AuditAction.PURCHASE_REQUEST_CREATED, "PURCHASE_REQUEST", otherRequest.getId(), Map.of("title", "Other"));

        mvc.perform(auth(get("/api/v1/dashboard/employee"), employee))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(1))
                .andExpect(jsonPath("$.countsByStatus.PENDING_APPROVAL").value(1))
                .andExpect(jsonPath("$.totalEstimatedAmount").value(250.00))
                .andExpect(jsonPath("$.recentRequests.length()").value(1))
                .andExpect(jsonPath("$.recentRequests[0].id").value(ownRequest.getId().toString()))
                .andExpect(jsonPath("$.recentActivity.length()").value(2))
                .andExpect(jsonPath("$.recentActivity[0].entityId").value(ownRequest.getId().toString()))
                .andExpect(jsonPath("$.recentActivity[1].entityId").value(ownRequest.getId().toString()));
    }

    @Test
    void managerFinanceAuditorAndAdminDashboardsAggregateAccuratelyAndSupportDateFiltering() throws Exception {
        Employee manager = createUser("flow-mgr", EmployeeRole.MANAGER, null);
        Employee employee = createUser("flow-emp", EmployeeRole.EMPLOYEE, manager.getId());
        Employee finance = createUser("flow-fin", EmployeeRole.FINANCE, null);
        Employee auditor = createUser("flow-aud", EmployeeRole.AUDITOR, null);
        Employee admin = createUser("flow-adm", EmployeeRole.ADMIN, null);
        Vendor vendor = createVendor();

        PurchaseRequest pendingPr = createRequest(employee, manager, vendor, new BigDecimal("100.00"));
        PurchaseRequest approvedPr = createRequest(employee, manager, vendor, new BigDecimal("500.00"));
        approvedPr.approve();
        requests.saveAndFlush(approvedPr);
        decisions.saveAndFlush(new ApprovalDecision(UUID.randomUUID(), approvedPr, manager, ApprovalDecisionType.APPROVED, "Approved"));

        PurchaseOrder po = new PurchaseOrder(UUID.randomUUID(), "PO-DASH-" + UUID.randomUUID(), approvedPr, vendor,
                finance, LocalDate.now(), List.of(new PurchaseOrder.PurchaseOrderItemData("Laptop", null,
                        BigDecimal.ONE, new BigDecimal("500.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("500.00"))), new BigDecimal("500.00"), BigDecimal.ZERO, new BigDecimal("500.00"));
        po.transitionTo(PurchaseOrderStatus.SENT);
        orders.saveAndFlush(po);

        Invoice invoice = new Invoice(UUID.randomUUID(), "INV-DASH-" + UUID.randomUUID(), po, vendor,
                LocalDate.now(), LocalDate.now().plusDays(15), new BigDecimal("500.00"), BigDecimal.ZERO,
                "ref.pdf", "inv.pdf", 123L);
        invoice.transitionTo(InvoiceStatus.UNDER_REVIEW);
        invoice.transitionTo(InvoiceStatus.VERIFIED);
        invoices.saveAndFlush(invoice);

        payments.saveAndFlush(new Payment(UUID.randomUUID(), invoice, "TXN-DASH-" + UUID.randomUUID(),
                LocalDate.now(), new BigDecimal("200.00"), PaymentMethod.BANK_TRANSFER, "Partial", finance));
        auditEvents.saveAndFlush(new AuditEvent(UUID.randomUUID(), finance.getId(), "PAYMENT_RECORDED",
                "PAYMENT", invoice.getId(), Instant.parse("2099-01-15T10:00:00Z"), "{\"amount\":200}"));

        // Move one old request outside the target date window to verify date-range filtering
        PurchaseRequest oldPr = createRequest(employee, manager, vendor, new BigDecimal("77.00"));
        jdbc.update("UPDATE purchase_requests SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2020-01-15T10:00:00Z")), oldPr.getId());

        // Isolate test records in a dedicated UTC date window so pre-existing DB rows do not affect assertions
        Timestamp targetTs = Timestamp.from(Instant.parse("2099-01-15T10:00:00Z"));
        jdbc.update("UPDATE purchase_requests SET created_at = ? WHERE id IN (?, ?)", targetTs, pendingPr.getId(), approvedPr.getId());
        jdbc.update("UPDATE manager_approval_decisions SET decided_at = ? WHERE purchase_request_id = ?", targetTs, approvedPr.getId());
        jdbc.update("UPDATE purchase_orders SET created_at = ? WHERE id = ?", targetTs, po.getId());
        jdbc.update("UPDATE invoices SET created_at = ? WHERE id = ?", targetTs, invoice.getId());
        jdbc.update("UPDATE payments SET created_at = ? WHERE invoice_id = ?", targetTs, invoice.getId());

        String targetDate = "2099-01-15";

        mvc.perform(auth(get("/api/v1/dashboard/manager").param("fromDate", targetDate).param("toDate", targetDate), manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingApprovalCount").value(1))
                .andExpect(jsonPath("$.totalDecisions").value(1))
                .andExpect(jsonPath("$.decisionCountsByType.APPROVED").value(1))
                .andExpect(jsonPath("$.pendingRequests[0].requestId").value(pendingPr.getId().toString()));

        mvc.perform(auth(get("/api/v1/dashboard/finance").param("fromDate", targetDate).param("toDate", targetDate), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseOrders.totalCount").value(1))
                .andExpect(jsonPath("$.purchaseOrders.totalOrderedAmount").value(500.00))
                .andExpect(jsonPath("$.invoices.countsByStatus.VERIFIED").value(1))
                .andExpect(jsonPath("$.payments.recordedCount").value(1))
                .andExpect(jsonPath("$.payments.totalRecordedAmount").value(200.00))
                .andExpect(jsonPath("$.payments.outstandingPayableAmount").value(300.00))
                .andExpect(jsonPath("$.spendByVendor[0].vendorId").value(vendor.getId().toString()));

        mvc.perform(auth(get("/api/v1/dashboard/auditor").param("fromDate", targetDate).param("toDate", targetDate), auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.procurementOverview.totalPurchaseRequests").value(2))
                .andExpect(jsonPath("$.procurementOverview.totalOrderedAmount").value(500.00))
                .andExpect(jsonPath("$.auditSummary.totalEvents").value(1));

        mvc.perform(auth(get("/api/v1/dashboard/admin").param("fromDate", targetDate).param("toDate", targetDate), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseRequests.totalCount").value(2))
                .andExpect(jsonPath("$.purchaseOrders.totalCount").value(1))
                .andExpect(jsonPath("$.payments.outstandingPayableAmount").value(300.00));

        mvc.perform(auth(get("/api/v1/dashboard/admin").param("fromDate", "2026-05-10").param("toDate", "2026-05-01"), admin))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dashboardControllerExposesOnlyReadOnlyGetEndpoints() {
        var methods = java.util.Arrays.stream(DashboardController.class.getDeclaredMethods()).toList();
        assertEquals(5, methods.stream().filter(m -> m.isAnnotationPresent(GetMapping.class)).count());
        assertTrue(methods.stream().noneMatch(m ->
                m.isAnnotationPresent(PostMapping.class)
                        || m.isAnnotationPresent(PutMapping.class)
                        || m.isAnnotationPresent(PatchMapping.class)
                        || m.isAnnotationPresent(DeleteMapping.class)));
    }

    @Test
    void aggregatesDiscrepancyStatsAndDistinctMonthlyVerifiedVsPaidExpenditure() throws Exception {
        Employee manager = createUser("disc-mgr", EmployeeRole.MANAGER, null);
        Employee employee = createUser("disc-emp", EmployeeRole.EMPLOYEE, manager.getId());
        Employee otherEmployee = createUser("disc-other", EmployeeRole.EMPLOYEE, manager.getId());
        Employee finance = createUser("disc-fin", EmployeeRole.FINANCE, null);
        Employee auditor = createUser("disc-aud", EmployeeRole.AUDITOR, null);
        Vendor vendor = createVendor();

        PurchaseRequest pr1 = createRequest(employee, manager, vendor, new BigDecimal("600.00"));
        pr1.approve();
        requests.saveAndFlush(pr1);
        PurchaseOrder po1 = new PurchaseOrder(UUID.randomUUID(), "PO-EXP-" + UUID.randomUUID().toString().substring(0, 6),
                pr1, vendor, finance, LocalDate.of(2026, 4, 5),
                List.of(new PurchaseOrder.PurchaseOrderItemData("Item", null, BigDecimal.ONE,
                        new BigDecimal("600.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("600.00"))),
                new BigDecimal("600.00"), BigDecimal.ZERO, new BigDecimal("600.00"));
        po1.transitionTo(PurchaseOrderStatus.SENT);
        orders.saveAndFlush(po1);

        Invoice verifiedInv = new Invoice(UUID.randomUUID(), "INV-EXP-1", po1, vendor,
                LocalDate.of(2026, 4, 10), null, new BigDecimal("600.00"), BigDecimal.ZERO,
                "ref1.pdf", "ref1.pdf", 100L);
        verifiedInv.transitionTo(InvoiceStatus.UNDER_REVIEW);
        verifiedInv.transitionTo(InvoiceStatus.VERIFIED);
        invoices.saveAndFlush(verifiedInv);

        payments.saveAndFlush(new Payment(UUID.randomUUID(), verifiedInv, "UTR-EXP-1",
                LocalDate.of(2026, 5, 12), new BigDecimal("250.00"), PaymentMethod.BANK_TRANSFER, null, finance));

        long baselineOpen = discrepancies.countByStatus("OPEN");
        long baselinePriceVariance = discrepancies.countOpenGroupedByType().stream()
                .filter(row -> "PRICE_VARIANCE".equals(row[0]))
                .mapToLong(row -> ((Number) row[1]).longValue())
                .sum();

        discrepancies.saveAndFlush(new InvoiceDiscrepancy(verifiedInv.getId(), "PRICE_VARIANCE",
                "600.00", "650.00", "Unit price variance"));

        mvc.perform(auth(get("/api/v1/dashboard/finance")
                        .param("fromDate", "2026-04-01")
                        .param("toDate", "2026-05-31"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discrepancies.openCount").value(baselineOpen + 1))
                .andExpect(jsonPath("$.discrepancies.openByType.PRICE_VARIANCE").value(baselinePriceVariance + 1))
                .andExpect(jsonPath("$.monthlyExpenditure[0].month").value("2026-04"))
                .andExpect(jsonPath("$.monthlyExpenditure[0].verifiedInvoicedAmount").value(600.00))
                .andExpect(jsonPath("$.monthlyExpenditure[0].paidAmount").value(0.00))
                .andExpect(jsonPath("$.monthlyExpenditure[1].month").value("2026-05"))
                .andExpect(jsonPath("$.monthlyExpenditure[1].verifiedInvoicedAmount").value(0.00))
                .andExpect(jsonPath("$.monthlyExpenditure[1].paidAmount").value(250.00));

        mvc.perform(auth(get("/api/v1/dashboard/auditor")
                        .param("fromDate", "2026-04-01")
                        .param("toDate", "2026-05-31"), auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discrepancies.openCount").value(baselineOpen + 1))
                .andExpect(jsonPath("$.monthlyExpenditure.length()").value(2));

        // Employee isolation: employee sees 1 open discrepancy, otherEmployee sees 0
        mvc.perform(auth(get("/api/v1/dashboard/employee"), employee))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openDiscrepancyCount").value(1));
        mvc.perform(auth(get("/api/v1/dashboard/employee"), otherEmployee))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openDiscrepancyCount").value(0));

        mvc.perform(auth(get("/api/v1/dashboard/manager"), manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamOpenDiscrepancyCount").value(1));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, Employee user) {
        return request.header("Authorization", "Bearer " + jwt.issue(user));
    }

    private Employee createUser(String suffix, EmployeeRole role, UUID managerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, manager_id, active) VALUES (?, ?, ?, ?, ?, ?, TRUE)",
                id, suffix, suffix + "-" + id + "@example.test", "not-used", role.name(), managerId);
        return employees.findById(id).orElseThrow();
    }

    private Vendor createVendor() {
        return vendors.saveAndFlush(new Vendor(UUID.randomUUID(), "Dash Vendor", null,
                UUID.randomUUID() + "@example.test", null, null, null, null, null, null));
    }

    private PurchaseRequest createRequest(Employee employee, Employee manager, Vendor vendor, BigDecimal unitPrice) {
        return requests.saveAndFlush(new PurchaseRequest(UUID.randomUUID(), "PR-DASH-" + UUID.randomUUID(), employee,
                manager, vendor, "Dash Request", "Business need", LocalDate.now().plusDays(2),
                List.of(new PurchaseRequest.PurchaseRequestItemData("Item", null, BigDecimal.ONE, unitPrice))));
    }
}
