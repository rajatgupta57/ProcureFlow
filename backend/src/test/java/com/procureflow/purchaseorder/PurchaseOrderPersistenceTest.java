package com.procureflow.purchaseorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaseorder.dto.PurchaseOrderItemRequest;
import com.procureflow.purchaseorder.dto.PurchaseOrderRequest;
import com.procureflow.purchaseorder.exception.PurchaseOrderStateException;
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
class PurchaseOrderPersistenceTest {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private VendorRepository vendorRepository;
    @Autowired private PurchaseRequestRepository requestRepository;
    @Autowired private PurchaseOrderRepository orderRepository;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private PurchaseOrderService service;

    @Test
    void createsRetrievesListsAndTransitionsOrderUsingMigratedSchema() {
        UUID financeId = UUID.randomUUID();
        UUID managerId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, active) "
                        + "VALUES (?, ?, ?, ?, 'FINANCE', TRUE)", financeId, "Finance User",
                financeId + "@example.com", "test-hash");
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, active) "
                        + "VALUES (?, ?, ?, ?, 'MANAGER', TRUE)", managerId, "Manager User",
                managerId + "@example.com", "test-hash");
        Employee finance = employeeRepository.findById(financeId).orElseThrow();
        UUID requesterId = UUID.randomUUID();
        Employee requester = employeeRepository.saveAndFlush(new Employee(requesterId, "Requesting Employee",
                requesterId + "@example.com", "test-hash", managerId));
        Employee manager = employeeRepository.findById(managerId).orElseThrow();
        Vendor vendor = vendorRepository.saveAndFlush(new Vendor(UUID.randomUUID(), "Order Supplier", null,
                UUID.randomUUID() + "@example.com", null, null, null, null, null, null));
        PurchaseRequest purchaseRequest = new PurchaseRequest(UUID.randomUUID(), "PR-PO-" + UUID.randomUUID(),
                requester, manager, vendor, "Equipment", "Approved equipment", LocalDate.now().plusDays(14),
                List.of(new PurchaseRequest.PurchaseRequestItemData("Monitor", "27 inch display",
                        new BigDecimal("3.00"), new BigDecimal("200.00"))));
        purchaseRequest.approve();
        purchaseRequest = requestRepository.saveAndFlush(purchaseRequest);

        PurchaseOrderRequest request = new PurchaseOrderRequest(purchaseRequest.getId(), vendor.getId(),
                LocalDate.now(), List.of(new PurchaseOrderItemRequest(purchaseRequest.getItems().getFirst().getId(),
                new BigDecimal("210.00"), new BigDecimal("18.00"))));
        long existingOrders = orderRepository.count();
        var created = service.create(financeId, request);

        assertTrue(created.poNumber().matches("PO-\\d{4}-\\d{6}"));
        assertEquals(new BigDecimal("630.00"), created.subtotal());
        assertEquals(new BigDecimal("113.40"), created.taxAmount());
        assertEquals(new BigDecimal("743.40"), created.totalAmount());
        assertEquals(created.id(), service.getById(created.id()).id());
        assertEquals(created.id(), service.getByNumber(created.poNumber()).id());
        assertEquals(1, service.list(PurchaseOrderStatus.CREATED, vendor.getId(),
                purchaseRequest.getId(), 0, 10).totalElements());

        var sent = service.updateStatus(financeId, created.id(), PurchaseOrderStatus.SENT);
        assertEquals(PurchaseOrderStatus.SENT, sent.status());
        assertThrows(PurchaseOrderStateException.class,
                () -> service.updateStatus(financeId, created.id(), PurchaseOrderStatus.CREATED));
        assertThrows(PurchaseOrderStateException.class, () -> service.create(financeId, request));
        assertEquals(existingOrders + 1, orderRepository.count());
        assertTrue(auditEvents.findAll().stream().anyMatch(e -> e.getActorId().equals(financeId)
                && e.getEntityId().equals(created.id()) && e.getAction().equals("PURCHASE_ORDER_CREATED")));
        assertTrue(auditEvents.findAll().stream().anyMatch(e -> e.getActorId().equals(financeId)
                && e.getEntityId().equals(created.id()) && e.getAction().equals("PURCHASE_ORDER_STATUS_CHANGED")));
    }
}
