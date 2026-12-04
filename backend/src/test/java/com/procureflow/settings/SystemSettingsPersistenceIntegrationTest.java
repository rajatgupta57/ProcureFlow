package com.procureflow.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.auth.JwtService;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.InvoiceService;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.processing.ExtractionStatus;
import com.procureflow.invoice.processing.GeminiInvoiceExtractor;
import com.procureflow.invoice.processing.InvoiceExtractionData;
import com.procureflow.invoice.processing.InvoiceProcessingService;
import com.procureflow.invoice.processing.MoneyComparison;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SystemSettingsPersistenceIntegrationTest {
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
    @Autowired private PurchaseRequestRepository requests;
    @Autowired private PurchaseOrderRepository orders;
    @Autowired private InvoiceService invoiceService;
    @Autowired private InvoiceProcessingService processingService;
    @Autowired private SystemSettingsService settingsService;
    @Autowired private MoneyComparison moneyComparison;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private GeminiInvoiceExtractor gemini;

    @AfterEach
    void restoreDefaultTolerance() {
        jdbc.update("UPDATE system_settings SET numeric_value = 0.50, updated_by = NULL WHERE setting_key = ?",
                SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR);
        settingsService.evictCache();
    }

    @Test
    void enforcesAdminOnlyAccessAndValidatesRangeWithAuditTrail() throws Exception {
        Employee admin = createUser(EmployeeRole.ADMIN, "admin");
        Employee finance = createUser(EmployeeRole.FINANCE, "fin");
        Employee manager = createUser(EmployeeRole.MANAGER, "mgr");
        Employee employee = createUser(EmployeeRole.EMPLOYEE, "emp");
        Employee auditor = createUser(EmployeeRole.AUDITOR, "aud");

        mvc.perform(get("/api/v1/admin/settings")).andExpect(status().isUnauthorized());

        for (Employee nonAdmin : List.of(finance, manager, employee, auditor)) {
            String token = jwt.issue(nonAdmin);
            mvc.perform(get("/api/v1/admin/settings")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/v1/admin/settings/" + SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"value\":\"1.00\"}"))
                    .andExpect(status().isForbidden());
        }

        String adminToken = jwt.issue(admin);
        mvc.perform(get("/api/v1/admin/settings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].key").value(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR))
                .andExpect(jsonPath("$[0].value").value("0.50"));

        mvc.perform(put("/api/v1/admin/settings/" + SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"10.01\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/v1/admin/settings/" + SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"-0.10\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/v1/admin/settings/" + SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"1.25\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("1.25"))
                .andExpect(jsonPath("$.updatedBy").value(admin.getId().toString()));

        assertEquals(new BigDecimal("1.25"), moneyComparison.getRoundingTolerance());
        assertTrue(auditEvents.findAll().stream()
                .anyMatch(e -> e.getAction().equals(AuditAction.SYSTEM_SETTING_UPDATED.name())
                        && e.getActorId().equals(admin.getId())));

        assertThrows(DataAccessException.class, () -> jdbc.update(
                "UPDATE system_settings SET numeric_value = 99.00 WHERE setting_key = ?",
                SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR));
    }

    @Test
    void runtimeRoundingToleranceUpdateChangesInvoiceMatchingWithoutRestart() throws Exception {
        Employee admin = createUser(EmployeeRole.ADMIN, "admin-rt");
        Employee finance = createUser(EmployeeRole.FINANCE, "fin-rt");
        Employee manager = createUser(EmployeeRole.MANAGER, "mgr-rt");
        Employee requester = createUser(EmployeeRole.EMPLOYEE, "emp-rt", manager);
        Vendor vendor = createVendor("Runtime Tolerance Vendors");

        PurchaseRequest pr = createApprovedPr(requester, manager, vendor);
        PurchaseOrder po = new PurchaseOrder(
                UUID.randomUUID(),
                "PO-RT-" + UUID.randomUUID().toString().substring(0, 8),
                pr, vendor, finance, LocalDate.now(),
                List.of(new PurchaseOrder.PurchaseOrderItemData("Server", "Rack Server",
                        new BigDecimal("1.00"), new BigDecimal("1000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("1000.00"))),
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"));
        po.transitionTo(PurchaseOrderStatus.SENT);
        orders.saveAndFlush(po);

        // Invoice 1: unit price differs by 0.40 INR -> passes at default 0.50 INR tolerance
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData(
                "INV-RT-1", LocalDate.now(), null, vendor.getCompanyName(), vendor.getGstin(),
                po.getPoNumber(), "INR", new BigDecimal("999.60"), BigDecimal.ZERO, new BigDecimal("999.60"),
                List.of(new InvoiceExtractionData.LineItem("Server", new BigDecimal("1.00"),
                        new BigDecimal("999.60"), BigDecimal.ZERO, new BigDecimal("999.60")))));
        var inv1 = invoiceService.register(finance.getId(),
                new InvoiceRequest("INV-RT-1-" + UUID.randomUUID().toString().substring(0, 6), po.getId(),
                        LocalDate.now(), null, new BigDecimal("999.60"), BigDecimal.ZERO),
                pdf("rt1.pdf"));
        var ext1 = processingService.process(finance.getId(), inv1.id());
        assertEquals(ExtractionStatus.MATCHED, ext1.getStatus());

        // Update setting at runtime to 0.00 INR
        settingsService.updateSetting(admin.getId(), SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR, "0.00");
        assertFalse(moneyComparison.matchesWithinTolerance(new BigDecimal("1000.00"), new BigDecimal("999.60")));

        // Create second PO for clean 0.40 INR comparison with 0.00 tolerance
        PurchaseOrder po2 = new PurchaseOrder(
                UUID.randomUUID(),
                "PO-RT2-" + UUID.randomUUID().toString().substring(0, 8),
                createApprovedPr(requester, manager, vendor), vendor, finance, LocalDate.now(),
                List.of(new PurchaseOrder.PurchaseOrderItemData("Server", "Rack Server",
                        new BigDecimal("1.00"), new BigDecimal("1000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("1000.00"))),
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"));
        po2.transitionTo(PurchaseOrderStatus.SENT);
        orders.saveAndFlush(po2);

        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData(
                "INV-RT-2", LocalDate.now(), null, vendor.getCompanyName(), vendor.getGstin(),
                po2.getPoNumber(), "INR", new BigDecimal("999.60"), BigDecimal.ZERO, new BigDecimal("999.60"),
                List.of(new InvoiceExtractionData.LineItem("Server", new BigDecimal("1.00"),
                        new BigDecimal("999.60"), BigDecimal.ZERO, new BigDecimal("999.60")))));
        var inv2 = invoiceService.register(finance.getId(),
                new InvoiceRequest("INV-RT-2-" + UUID.randomUUID().toString().substring(0, 6), po2.getId(),
                        LocalDate.now(), null, new BigDecimal("999.60"), BigDecimal.ZERO),
                pdf("rt2.pdf"));
        var ext2 = processingService.process(finance.getId(), inv2.id());
        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, ext2.getStatus());
    }

    private Employee createUser(EmployeeRole role, String prefix) {
        return createUser(role, prefix, null);
    }

    private Employee createUser(EmployeeRole role, String prefix, Employee manager) {
        return employees.saveAndFlush(new Employee(
                UUID.randomUUID(), prefix + " User",
                prefix + "-" + UUID.randomUUID().toString().substring(0, 6) + "@procureflow.test",
                "$2a$10$test", role, manager == null ? null : manager.getId()));
    }

    private Vendor createVendor(String name) {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return vendors.saveAndFlush(new Vendor(
                UUID.randomUUID(), name + " " + suffix, "Contact",
                "vendor-" + suffix + "@test.com", "9999999999",
                "27AABCU" + suffix + "1Z", "Road", "Pune", "MH", "411001"));
    }

    private PurchaseRequest createApprovedPr(Employee requester, Employee manager, Vendor vendor) {
        PurchaseRequest pr = new PurchaseRequest(
                UUID.randomUUID(), "PR-" + UUID.randomUUID().toString().substring(0, 8),
                requester, manager, vendor, "IT Gear", "Need hardware",
                LocalDate.now().plusDays(10),
                List.of(new PurchaseRequest.PurchaseRequestItemData("Server", "Rack Server",
                        new BigDecimal("1.00"), new BigDecimal("1000.00"))));
        pr.approve();
        return requests.saveAndFlush(pr);
    }

    private MockMultipartFile pdf(String name) {
        return new MockMultipartFile("file", name, "application/pdf",
                "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes(StandardCharsets.UTF_8));
    }
}
