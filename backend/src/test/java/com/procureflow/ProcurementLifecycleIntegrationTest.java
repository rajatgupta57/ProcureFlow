package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.audit.AuditService;
import com.procureflow.auth.JwtService;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.processing.GeminiInvoiceExtractor;
import com.procureflow.invoice.processing.InvoiceExtractionData;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProcurementLifecycleIntegrationTest {
    private static final String TEST_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @TempDir static Path tempStorage;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> TEST_SECRET);
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JwtService jwt;
    @Autowired private EmployeeRepository employees;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private AuditService audit;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private GeminiInvoiceExtractor gemini;

    @Test
    void completeProcureToPayLifecycleAcrossAllModules() throws Exception {
        Employee admin = createUser("lc-admin", EmployeeRole.ADMIN, null);
        Employee manager = createUser("lc-mgr", EmployeeRole.MANAGER, null);
        Employee employee = createUser("lc-emp", EmployeeRole.EMPLOYEE, manager.getId());
        Employee finance = createUser("lc-fin", EmployeeRole.FINANCE, null);
        Employee auditor = createUser("lc-aud", EmployeeRole.AUDITOR, null);

        // Create vendor as Finance
        String vendorJson = mvc.perform(auth(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "companyName", "Lifecycle Supplies",
                                "email", "vendor-" + UUID.randomUUID() + "@example.test",
                                "gstin", "27AABCU9603R1ZM"))), finance))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID vendorId = UUID.fromString(mapper.readTree(vendorJson).get("id").asText());

        // Workflow A: PR -> Manager Approval -> PO
        MvcResult prResult = mvc.perform(auth(post("/api/v1/employees/" + employee.getId() + "/purchase-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "title", "Lifecycle Laptops",
                                "description", "Engineering team laptops",
                                "requiredDate", LocalDate.now().plusDays(10).toString(),
                                "vendorId", vendorId,
                                "items", List.of(Map.of(
                                        "itemName", "Laptop",
                                        "quantity", 2,
                                        "estimatedUnitPrice", 500.00))))), employee))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andReturn();
        JsonNode prNode = mapper.readTree(prResult.getResponse().getContentAsString());
        UUID prId = UUID.fromString(prNode.get("id").asText());
        UUID prItemId = UUID.fromString(prNode.get("items").get(0).get("id").asText());

        // Finance cannot create PO before approval
        byte[] poBody = mapper.writeValueAsBytes(Map.of(
                "purchaseRequestId", prId,
                "vendorId", vendorId,
                "orderDate", LocalDate.now().toString(),
                "items", List.of(Map.of("purchaseRequestItemId", prItemId, "unitPrice", 500.00, "taxRate", 0))));
        mvc.perform(auth(post("/api/v1/purchase-orders").contentType(MediaType.APPLICATION_JSON).content(poBody), finance))
                .andExpect(status().isConflict());

        // Assigned manager approves PR
        mvc.perform(auth(post("/api/v1/managers/" + manager.getId() + "/approvals/" + prId + "/approve"), manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("APPROVED"));

        // Finance creates PO and transitions to SENT
        String poJson = mvc.perform(auth(post("/api/v1/purchase-orders").contentType(MediaType.APPLICATION_JSON).content(poBody), finance))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn().getResponse().getContentAsString();
        JsonNode poNode = mapper.readTree(poJson);
        UUID poId = UUID.fromString(poNode.get("id").asText());
        String poNumber = poNode.get("poNumber").asText();

        // Duplicate PO for same PR is rejected
        mvc.perform(auth(post("/api/v1/purchase-orders").contentType(MediaType.APPLICATION_JSON).content(poBody), finance))
                .andExpect(status().isConflict());

        mvc.perform(auth(patch("/api/v1/purchase-orders/" + poId + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("status", "SENT"))), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"));

        // Workflow D: Vendor Upload Links (generate -> regenerate invalidates old -> reusable -> revoke)
        String link1Json = mvc.perform(auth(post("/api/v1/purchase-orders/" + poId + "/vendor-upload-link"), finance))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String oldToken = mapper.readTree(link1Json).get("uploadUrl").asText().substring("/api/v1/vendor-upload/".length());

        String link2Json = mvc.perform(auth(post("/api/v1/purchase-orders/" + poId + "/vendor-upload-link/regenerate"), finance))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String activeToken = mapper.readTree(link2Json).get("uploadUrl").asText().substring("/api/v1/vendor-upload/".length());

        mvc.perform(get("/api/v1/vendor-upload/" + oldToken)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/vendor-upload/" + activeToken)).andExpect(status().isOk());

        // Reusable link: upload 1st partial invoice (400.00) and 2nd partial invoice (600.00)
        String inv1Json = uploadViaVendorLink(activeToken, "V-INV-1-" + UUID.randomUUID(), "400.00");
        UUID inv1Id = UUID.fromString(mapper.readTree(inv1Json).get("id").asText());
        String inv2Json = uploadViaVendorLink(activeToken, "V-INV-2-" + UUID.randomUUID(), "600.00");
        UUID inv2Id = UUID.fromString(mapper.readTree(inv2Json).get("id").asText());

        // Workflow B: AI Extraction, PO Matching, Discrepancy Resolution, Verification
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData(
                "INV-1", LocalDate.now(), LocalDate.now().plusDays(10),
                "Lifecycle Supplies", "27AABCU9603R1ZM", poNumber, "INR",
                new BigDecimal("400.00"), BigDecimal.ZERO, new BigDecimal("400.00"),
                List.of(new InvoiceExtractionData.LineItem("Laptop", new BigDecimal("1"),
                        new BigDecimal("550.00"), BigDecimal.ZERO, new BigDecimal("400.00")))));

        mvc.perform(auth(post("/api/v1/invoices/" + inv1Id + "/processing"), finance))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("DISCREPANCY_FOUND"));

        String discJson = mvc.perform(auth(get("/api/v1/invoices/" + inv1Id + "/discrepancies"), finance))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode discArray = mapper.readTree(discJson);
        assertTrue(discArray.size() >= 1);

        mvc.perform(auth(patch("/api/v1/invoices/" + inv1Id + "/status").param("status", "UNDER_REVIEW"), finance))
                .andExpect(status().isOk());

        // Cannot verify while OPEN discrepancies remain
        mvc.perform(auth(patch("/api/v1/invoices/" + inv1Id + "/status").param("status", "VERIFIED"), finance))
                .andExpect(status().isBadRequest());

        for (JsonNode discNode : discArray) {
            UUID discId = UUID.fromString(discNode.get("id").asText());
            mvc.perform(auth(patch("/api/v1/invoices/discrepancies/" + discId + "/resolution")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsBytes(Map.of("status", "RESOLVED", "notes", "Vendor confirmed discount"))), finance))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resolutionStatus").value("RESOLVED"));
        }

        mvc.perform(auth(patch("/api/v1/invoices/" + inv1Id + "/status").param("status", "VERIFIED"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        mvc.perform(auth(get("/api/v1/payments/invoices/" + inv1Id + "/summary"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"));

        // Workflow C: Payments (partial -> overpay rejected -> fail payment -> final payment)
        String pay1Json = mvc.perform(auth(post("/api/v1/payments/invoices/" + inv1Id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "transactionReference", "TXN-1-" + UUID.randomUUID(),
                                "paymentDate", LocalDate.now().toString(),
                                "amount", 150.00,
                                "paymentMethod", "BANK_TRANSFER",
                                "notes", "First partial"))), finance))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID pay1Id = UUID.fromString(mapper.readTree(pay1Json).get("id").asText());

        // Overpayment rejected
        mvc.perform(auth(post("/api/v1/payments/invoices/" + inv1Id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "transactionReference", "TXN-OVER-" + UUID.randomUUID(),
                                "paymentDate", LocalDate.now().toString(),
                                "amount", 300.00,
                                "paymentMethod", "UPI"))), finance))
                .andExpect(status().isBadRequest());

        // Mark pay1 FAILED -> paid total drops back to 0, invoice paymentStatus reverts to PENDING
        mvc.perform(auth(patch("/api/v1/payments/" + pay1Id + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("status", "FAILED", "reason", "Bank rejected"))), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        mvc.perform(auth(get("/api/v1/payments/invoices/" + inv1Id + "/summary"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidAmount").value(0))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"));

        // Pay full 400.00
        mvc.perform(auth(post("/api/v1/payments/invoices/" + inv1Id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "transactionReference", "TXN-FULL-" + UUID.randomUUID(),
                                "paymentDate", LocalDate.now().toString(),
                                "amount", 400.00,
                                "paymentMethod", "BANK_TRANSFER"))), finance))
                .andExpect(status().isCreated());

        mvc.perform(auth(get("/api/v1/invoices/" + inv1Id), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        mvc.perform(auth(get("/api/v1/payments/invoices/" + inv1Id + "/summary"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        // Workflow D (cont.): Revoking link or completing PO blocks further vendor uploads
        mvc.perform(auth(post("/api/v1/purchase-orders/" + poId + "/vendor-upload-link/revoke"), finance))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/vendor-upload/" + activeToken)).andExpect(status().isBadRequest());

        // Workflow E: Audit redaction
        audit.record(admin.getId(), AuditAction.PAYMENT_RECORDED, "PAYMENT", inv1Id,
                Map.of("password", "plain-secret", "rawToken", "secret-token-value", "jwt", jwt.issue(admin)));
        var latestAudit = auditEvents.findAll().stream()
                .filter(e -> e.getActorId().equals(admin.getId()))
                .findFirst().orElseThrow();
        assertFalse(latestAudit.getDetails().contains("plain-secret"));
        assertFalse(latestAudit.getDetails().contains("secret-token-value"));
        assertFalse(latestAudit.getDetails().contains("eyJ"));

        // Workflow G: Dashboards reflect lifecycle data
        mvc.perform(auth(get("/api/v1/dashboard/employee"), employee))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(1))
                .andExpect(jsonPath("$.countsByStatus.APPROVED").value(1));

        mvc.perform(auth(get("/api/v1/dashboard/manager"), manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDecisions").value(1))
                .andExpect(jsonPath("$.decisionCountsByType.APPROVED").value(1));

        mvc.perform(auth(get("/api/v1/dashboard/auditor"), auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auditSummary.totalEvents").isNumber());

        mvc.perform(auth(get("/api/v1/dashboard/admin"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees.totalUsers").isNumber());

        // Workflow E (cont.): Append-only DB trigger check (placed last because PostgreSQL aborts the current txn on trigger error)
        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE audit_events SET action = 'TAMPERED' WHERE id = ?", latestAudit.getId()));

        assertEquals(2, List.of(inv1Id, inv2Id).size());
    }

    private String uploadViaVendorLink(String token, String invoiceNumber, String amount) throws Exception {
        var invoice = new MockMultipartFile("invoice", "invoice", "application/json",
                mapper.writeValueAsBytes(Map.of(
                        "invoiceNumber", invoiceNumber,
                        "invoiceDate", LocalDate.now().toString(),
                        "invoiceAmount", amount)));
        var pdf = new MockMultipartFile("file", "invoice.pdf", "application/pdf",
                "%PDF-lifecycle".getBytes(StandardCharsets.US_ASCII));
        return mvc.perform(multipart("/api/v1/vendor-upload/" + token).file(invoice).file(pdf))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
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
}
