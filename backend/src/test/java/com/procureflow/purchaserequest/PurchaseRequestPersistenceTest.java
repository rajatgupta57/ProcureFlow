package com.procureflow.purchaserequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.purchaserequest.dto.PurchaseRequestItemRequest;
import com.procureflow.purchaserequest.dto.PurchaseRequestRequest;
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
class PurchaseRequestPersistenceTest {
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private VendorRepository vendorRepository;
    @Autowired private PurchaseRequestRepository purchaseRequestRepository;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private PurchaseRequestService purchaseRequestService;

    @Test
    void createsAndLoadsRequestWithUserVendorAndItemsFromTheDesignedSchema() {
        UUID managerId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, active) "
                        + "VALUES (?, ?, ?, ?, 'MANAGER', TRUE)", managerId, "Manager Test",
                "manager-" + managerId + "@example.com", "test-hash");
        UUID employeeId = UUID.randomUUID();
        employeeRepository.saveAndFlush(new Employee(employeeId, "Employee Test",
                "employee-" + employeeId + "@example.com", "test-hash", managerId));
        UUID vendorId = UUID.randomUUID();
        vendorRepository.saveAndFlush(new Vendor(vendorId, "Vendor Test", null,
                "vendor-" + vendorId + "@example.com", null, null, null, null, null, null));

        var response = purchaseRequestService.create(employeeId, new PurchaseRequestRequest("Office supplies",
                "Supplies for the new office", LocalDate.now().plusDays(10), vendorId, List.of(
                new PurchaseRequestItemRequest("Desk", null, new BigDecimal("2.00"), new BigDecimal("100.00")),
                new PurchaseRequestItemRequest("Chair", null, new BigDecimal("2.00"), new BigDecimal("75.50")))));

        PurchaseRequest persisted = purchaseRequestRepository.findById(response.id()).orElseThrow();
        assertNotNull(persisted.getId());
        assertEquals(employeeId, persisted.getRequestedById());
        assertEquals(managerId, persisted.getAssignedManagerId());
        assertEquals(vendorId, persisted.getVendorId());
        assertEquals(new BigDecimal("351.00"), persisted.getEstimatedAmount());
        assertEquals(2, persisted.getItems().size());
        assertEquals(PurchaseRequestStatus.PENDING_APPROVAL, persisted.getStatus());
        var event = auditEvents.findAll().stream().filter(e -> e.getEntityId().equals(response.id())
                && e.getAction().equals("PURCHASE_REQUEST_CREATED")).findFirst().orElseThrow();
        assertEquals(employeeId, event.getActorId());
    }
}
