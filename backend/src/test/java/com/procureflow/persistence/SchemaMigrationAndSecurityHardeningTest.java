package com.procureflow.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.auth.JwtService;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.LocalFileStorageService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SchemaMigrationAndSecurityHardeningTest {
    private static final String TEST_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @TempDir static Path tempStorage;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> TEST_SECRET);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired EmployeeRepository employees;
    @Autowired LocalFileStorageService storage;
    @Autowired ObjectMapper mapper;

    @Test
    void flywayMigrationsV1ThroughV15AreAppliedCleanlyWithExpectedTablesAndIndexes() {
        List<Map<String, Object>> history = jdbc.queryForList(
                "SELECT version, success FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank");
        assertTrue(history.size() >= 15, "Expected at least 15 Flyway migrations V1..V15");
        for (int i = 1; i <= 15; i++) {
            String expectedVersion = String.valueOf(i);
            boolean foundAndSucceeded = history.stream()
                    .anyMatch(row -> expectedVersion.equals(row.get("version"))
                            && Boolean.TRUE.equals(row.get("success")));
            assertTrue(foundAndSucceeded, "Expected Flyway migration V" + i + " to be applied with success=true");
        }

        List<String> expectedTables = List.of(
                "vendors", "users", "purchase_requests", "purchase_request_items",
                "manager_approval_decisions", "purchase_orders", "purchase_order_items",
                "invoices", "invoice_extractions", "invoice_extracted_items",
                "invoice_discrepancies", "payments", "vendor_upload_links",
                "audit_events", "system_settings");
        for (String table : expectedTables) {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?",
                    Integer.class, table);
            assertEquals(1, count, "Expected table " + table + " to exist");
        }

        for (String indexName : List.of("uq_po_active_per_request", "uq_po_active_replacement")) {
            Integer indexCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = 'public' AND indexname = ?",
                    Integer.class, indexName);
            assertEquals(1, indexCount, "Expected partial unique index " + indexName);
        }
    }

    @Test
    void localFileStorageSanitizesPathTraversalAndControlCharactersInOriginalFilename() throws Exception {
        var file = new MockMultipartFile(
                "file",
                "../../evil\r\nname\"<>.pdf",
                "application/pdf",
                "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII));

        var stored = storage.store(file);
        assertTrue(stored.reference().matches("[0-9a-fA-F-]{36}\\.pdf"));
        assertFalse(stored.originalFileName().contains(".."));
        assertFalse(stored.originalFileName().contains("\r"));
        assertFalse(stored.originalFileName().contains("\n"));
        assertFalse(stored.originalFileName().contains("/"));
        assertFalse(stored.originalFileName().contains("\\"));
        assertTrue(Files.exists(tempStorage.resolve(stored.reference())));
    }

    @Test
    void actuatorHealthDoesNotExposeInternalComponentsByDefaultAndValidationErrorsAreStructured() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());

        UUID financeId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, active) VALUES (?, ?, ?, ?, 'FINANCE', TRUE)",
                financeId, "Sec Finance", "sec-fin-" + financeId + "@example.test", "not-used");
        Employee finance = employees.findById(financeId).orElseThrow();
        String token = jwt.issue(finance);

        // Malformed UUID
        mvc.perform(get("/api/v1/purchase-orders/not-a-uuid")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        // MIME spoofing: .pdf extension with non-PDF magic bytes
        var invoicePart = new MockMultipartFile(
                "invoice",
                "invoice",
                "application/json",
                mapper.writeValueAsBytes(Map.of(
                        "invoiceNumber", "INV-SPOOF-1",
                        "purchaseOrderId", UUID.randomUUID().toString(),
                        "invoiceDate", "2026-12-01",
                        "invoiceAmount", 100.00)));
        var spoofedPdf = new MockMultipartFile(
                "file",
                "spoofed.pdf",
                "application/pdf",
                "NOT-A-PDF-SCRIPT".getBytes(StandardCharsets.US_ASCII));
        mvc.perform(multipart("/api/v1/invoices")
                        .file(invoicePart)
                        .file(spoofedPdf)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Uploaded file is not a valid PDF"));

        // Negative monetary value in PO creation
        mvc.perform(post("/api/v1/purchase-orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "purchaseRequestId", UUID.randomUUID(),
                                "vendorId", UUID.randomUUID(),
                                "orderDate", "2026-12-01",
                                "items", List.of(Map.of(
                                        "purchaseRequestItemId", UUID.randomUUID(),
                                        "unitPrice", -10,
                                        "taxRate", 18))))))
                .andExpect(status().isBadRequest());
    }
}
