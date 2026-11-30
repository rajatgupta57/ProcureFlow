package com.procureflow.managerapproval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ManagerApprovalPersistenceTest {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private VendorRepository vendorRepository;
    @Autowired private PurchaseRequestRepository requestRepository;
    @Autowired private ApprovalDecisionRepository decisionRepository;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private ManagerApprovalService service;

    @Test
    void persistsDecisionAndUpdatesRequestStatus() {
        UUID managerId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, active) VALUES (?, ?, ?, ?, 'MANAGER', TRUE)",
                managerId, "Approval Manager", managerId + "@example.com", "hash");
        UUID employeeId = UUID.randomUUID();
        Employee employee = employeeRepository.saveAndFlush(new Employee(employeeId, "Approval Employee",
                employeeId + "@example.com", "hash", managerId));
        Employee manager = employeeRepository.findById(managerId).orElseThrow();
        Vendor vendor = vendorRepository.saveAndFlush(new Vendor(UUID.randomUUID(), "Approval Vendor", null,
                UUID.randomUUID() + "@example.com", null, null, null, null, null, null));
        var request = requestRepository.saveAndFlush(new com.procureflow.purchaserequest.PurchaseRequest(
                UUID.randomUUID(), "PR-INT-" + UUID.randomUUID(), employee, manager, vendor, "Test request",
                "Test reason", LocalDate.now().plusDays(2), List.of(
                new com.procureflow.purchaserequest.PurchaseRequest.PurchaseRequestItemData("Item", null,
                        BigDecimal.ONE, new BigDecimal("25.00")))));

        var decision = service.reject(managerId, request.getId(), "Budget unavailable");

        assertNotNull(decision.id());
        assertEquals(managerId, decision.managerId());
        assertEquals(ApprovalDecisionType.REJECTED, decision.decision());
        assertEquals("Budget unavailable", decision.reason());
        assertNotNull(decision.decidedAt());
        assertEquals(1, decisionRepository.count());
        assertEquals(PurchaseRequestStatus.REJECTED, requestRepository.findById(request.getId()).orElseThrow().getStatus());

        var pendingRequest = requestRepository.saveAndFlush(new com.procureflow.purchaserequest.PurchaseRequest(
                UUID.randomUUID(), "PR-INT-" + UUID.randomUUID(), employee, manager, vendor, "Approved request",
                "Test approval", LocalDate.now().plusDays(3), List.of(
                new com.procureflow.purchaserequest.PurchaseRequest.PurchaseRequestItemData("Item", null,
                        BigDecimal.ONE, new BigDecimal("15.00")))));
        var approval = service.approve(managerId, pendingRequest.getId());
        assertEquals(ApprovalDecisionType.APPROVED, approval.decision());
        assertEquals(managerId, approval.managerId());
        assertEquals(PurchaseRequestStatus.APPROVED,
                requestRepository.findById(pendingRequest.getId()).orElseThrow().getStatus());
        assertTrue(auditEvents.findAll().stream().anyMatch(e -> e.getActorId().equals(managerId)
                && e.getEntityId().equals(request.getId()) && e.getAction().equals("PURCHASE_REQUEST_REJECTED")));
        assertTrue(auditEvents.findAll().stream().anyMatch(e -> e.getActorId().equals(managerId)
                && e.getEntityId().equals(pendingRequest.getId()) && e.getAction().equals("PURCHASE_REQUEST_APPROVED")));
    }
}
