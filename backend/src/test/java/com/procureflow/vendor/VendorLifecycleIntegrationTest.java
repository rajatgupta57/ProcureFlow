package com.procureflow.vendor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.auth.JwtService;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.purchaserequest.PurchaseRequestService;
import com.procureflow.purchaserequest.dto.PurchaseRequestItemRequest;
import com.procureflow.purchaserequest.dto.PurchaseRequestRequest;
import com.procureflow.purchaserequest.exception.InvalidPurchaseRequestException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VendorLifecycleIntegrationTest {
    private static final String TEST_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @TempDir static Path tempStorage;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> TEST_SECRET);
    }

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private EmployeeRepository employees;
    @Autowired private VendorRepository vendors;
    @Autowired private PurchaseRequestService purchaseRequestService;
    @Autowired private AuditEventRepository auditEvents;

    @Test
    void supportsVendorLifecycleFilteringAuditEventsAndProcurementGuards() throws Exception {
        Employee finance = saveUser(EmployeeRole.FINANCE, null);
        Employee auditor = saveUser(EmployeeRole.AUDITOR, null);
        Employee manager = saveUser(EmployeeRole.MANAGER, null);
        Employee employee = saveUser(EmployeeRole.EMPLOYEE, manager.getId());

        String financeToken = jwt.issue(finance);
        String auditorToken = jwt.issue(auditor);
        String employeeToken = jwt.issue(employee);

        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String email = "vendor-" + suffix.toLowerCase() + "@test.com";

        // Finance can create vendor
        mvc.perform(post("/api/v1/vendors")
                        .header("Authorization", "Bearer " + financeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Lifecycle Vendor %s",
                                  "email": "%s",
                                  "city": "Mumbai",
                                  "state": "Maharashtra"
                                }
                                """.formatted(suffix, email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isActive").value(true));

        Vendor vendor = vendors.findAll().stream()
                .filter(v -> v.getEmail().equalsIgnoreCase(email))
                .findFirst().orElseThrow();

        // Employee & Auditor cannot mutate vendors
        mvc.perform(patch("/api/v1/vendors/" + vendor.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/vendors/" + vendor.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + auditorToken))
                .andExpect(status().isForbidden());

        // Auditor can read vendor list & paged search
        mvc.perform(get("/api/v1/vendors/search?active=true&search=" + suffix)
                        .header("Authorization", "Bearer " + auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Update vendor
        mvc.perform(put("/api/v1/vendors/" + vendor.getId())
                        .header("Authorization", "Bearer " + financeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Lifecycle Vendor %s Updated",
                                  "email": "%s",
                                  "city": "Pune",
                                  "state": "Maharashtra"
                                }
                                """.formatted(suffix, email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Pune"));

        // Deactivate vendor
        mvc.perform(patch("/api/v1/vendors/" + vendor.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + financeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));
        assertFalse(vendors.findById(vendor.getId()).orElseThrow().isActive());

        // Inactive vendor appears under active=false filter, excluded from /active
        mvc.perform(get("/api/v1/vendors?active=false&search=" + suffix)
                        .header("Authorization", "Bearer " + financeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(vendor.getId().toString()));
        mvc.perform(get("/api/v1/vendors/active")
                        .header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='%s')]".formatted(vendor.getId())).doesNotExist());

        // Inactive vendor cannot be selected for a new purchase request
        org.junit.jupiter.api.Assertions.assertThrows(InvalidPurchaseRequestException.class,
                () -> purchaseRequestService.create(employee.getId(), new PurchaseRequestRequest(
                        "Test PR", "Need item", LocalDate.now().plusDays(5), vendor.getId(),
                        List.of(new PurchaseRequestItemRequest("Item", null, BigDecimal.ONE, BigDecimal.TEN)))));

        // Reactivate vendor
        mvc.perform(patch("/api/v1/vendors/" + vendor.getId() + "/reactivate")
                        .header("Authorization", "Bearer " + financeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(true));

        // Reactivated vendor can be used for a new purchase request
        var pr = purchaseRequestService.create(employee.getId(), new PurchaseRequestRequest(
                "Test PR", "Need item", LocalDate.now().plusDays(5), vendor.getId(),
                List.of(new PurchaseRequestItemRequest("Item", null, BigDecimal.ONE, BigDecimal.TEN))));
        assertEquals(vendor.getId(), pr.vendorId());

        var vendorAudits = auditEvents.findAll().stream()
                .filter(e -> e.getEntityId().equals(vendor.getId()))
                .toList();
        assertTrue(vendorAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.VENDOR_CREATED.name())));
        assertTrue(vendorAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.VENDOR_UPDATED.name())));
        assertTrue(vendorAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.VENDOR_DEACTIVATED.name())));
        assertTrue(vendorAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.VENDOR_REACTIVATED.name())));
    }

    private Employee saveUser(EmployeeRole role, UUID managerId) {
        return employees.saveAndFlush(new Employee(
                UUID.randomUUID(),
                role.name() + " User",
                role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 6) + "@procureflow.test",
                "$2a$10$hash",
                role,
                managerId));
    }
}
