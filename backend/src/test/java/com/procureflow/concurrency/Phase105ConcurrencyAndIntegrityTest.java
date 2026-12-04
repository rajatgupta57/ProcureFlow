package com.procureflow.concurrency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.procureflow.invoice.InvoiceService;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.invoice.processing.GeminiInvoiceExtractor;
import com.procureflow.invoice.processing.InvoiceDiscrepancyRepository;
import com.procureflow.invoice.processing.InvoiceExtractionData;
import com.procureflow.invoice.processing.InvoiceProcessingService;
import com.procureflow.purchaseorder.PurchaseOrderService;
import com.procureflow.purchaseorder.dto.PurchaseOrderItemRequest;
import com.procureflow.purchaseorder.dto.PurchaseOrderRequest;
import com.procureflow.purchaseorder.exception.PurchaseOrderStateException;
import com.procureflow.settings.SystemSettingsService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class Phase105ConcurrencyAndIntegrityTest {
    @TempDir static Path tempStorage;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;
    @Autowired InvoiceService invoiceService;
    @Autowired InvoiceProcessingService processingService;
    @Autowired InvoiceDiscrepancyRepository discrepancyRepository;
    @Autowired PurchaseOrderService poService;
    @Autowired SystemSettingsService settingsService;
    @MockitoBean GeminiInvoiceExtractor gemini;

    @Test
    void concurrentDuplicateInvoiceRegistrationAllowsOnlyOneSuccess() throws Exception {
        UUID finance = UUID.randomUUID(), requester = UUID.randomUUID(), manager = UUID.randomUUID();
        UUID vendor = UUID.randomUUID(), pr = UUID.randomUUID(), po = UUID.randomUUID();
        String duplicateNumber = "INV-RACE-" + UUID.randomUUID().toString().substring(0, 8);

        new TransactionTemplate(txManager).executeWithoutResult(tx -> {
            insertUser(finance, "FINANCE");
            insertUser(requester, "EMPLOYEE");
            insertUser(manager, "MANAGER");
            jdbc.update("INSERT INTO vendors(id,company_name,email) VALUES (?,?,?)",
                    vendor, "Race Vendor", vendor + "@test.invalid");
            jdbc.update("INSERT INTO purchase_requests(id,request_number,requested_by,assigned_manager_id,vendor_id,title,reason,required_date,status) VALUES (?,?,?,?,?,?,?,?,?)",
                    pr, "PR-" + pr, requester, manager, vendor, "Goods", "Need", LocalDate.now(), "APPROVED");
            jdbc.update("INSERT INTO purchase_orders(id,po_number,purchase_request_id,vendor_id,created_by,order_date,subtotal,tax_amount,total_amount,status) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    po, "PO-" + po, pr, vendor, finance, LocalDate.now(),
                    new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"), "SENT");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2), start = new CountDownLatch(1);
        try {
            Callable<Boolean> attempt = () -> {
                ready.countDown();
                start.await();
                try {
                    var pdf = new MockMultipartFile("file", "inv.pdf", "application/pdf",
                            "%PDF-1.4\ntest".getBytes(StandardCharsets.US_ASCII));
                    invoiceService.register(finance, new InvoiceRequest(
                            duplicateNumber, po, LocalDate.now(), null, new BigDecimal("50.00"), BigDecimal.ZERO), pdf);
                    return true;
                } catch (InvoiceRuleException expected) {
                    return false;
                }
            };
            Future<Boolean> f1 = executor.submit(attempt);
            Future<Boolean> f2 = executor.submit(attempt);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS));

            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM invoices WHERE purchase_order_id = ? AND invoice_number = ?",
                    Integer.class, po, duplicateNumber);
            assertEquals(1, count);
        } finally {
            executor.shutdownNow();
            cleanupPoGraph(po, pr, vendor, finance, requester, manager);
        }
    }

    @Test
    void concurrentDiscrepancyResolutionAllowsOnlyOneWinnerAndOneAuditEvent() throws Exception {
        UUID finance = UUID.randomUUID(), requester = UUID.randomUUID(), manager = UUID.randomUUID();
        UUID vendor = UUID.randomUUID(), pr = UUID.randomUUID(), po = UUID.randomUUID();
        UUID invoice = UUID.randomUUID(), discrepancy = UUID.randomUUID();

        new TransactionTemplate(txManager).executeWithoutResult(tx -> {
            insertUser(finance, "FINANCE");
            insertUser(requester, "EMPLOYEE");
            insertUser(manager, "MANAGER");
            jdbc.update("INSERT INTO vendors(id,company_name,email) VALUES (?,?,?)",
                    vendor, "Disc Vendor", vendor + "@test.invalid");
            jdbc.update("INSERT INTO purchase_requests(id,request_number,requested_by,assigned_manager_id,vendor_id,title,reason,required_date,status) VALUES (?,?,?,?,?,?,?,?,?)",
                    pr, "PR-" + pr, requester, manager, vendor, "Goods", "Need", LocalDate.now(), "APPROVED");
            jdbc.update("INSERT INTO purchase_orders(id,po_number,purchase_request_id,vendor_id,created_by,order_date,subtotal,tax_amount,total_amount,status) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    po, "PO-" + po, pr, vendor, finance, LocalDate.now(),
                    new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"), "SENT");
            jdbc.update("INSERT INTO invoices(id,invoice_number,purchase_order_id,vendor_id,invoice_date,invoice_amount,currency,file_reference,original_file_name,file_size_bytes,status) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    invoice, "INV-" + invoice, po, vendor, LocalDate.now(),
                    new BigDecimal("110.00"), "INR", "f.pdf", "f.pdf", 10, "UNDER_REVIEW");
            jdbc.update("INSERT INTO invoice_discrepancies(id,invoice_id,discrepancy_type,expected_value,actual_value,description,resolution_status) VALUES (?,?,?,?,?,?,?)",
                    discrepancy, invoice, "AMOUNT_EXCEEDS_PO", "100.00", "110.00", "Exceeds PO", "OPEN");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2), start = new CountDownLatch(1);
        try {
            Callable<Boolean> attempt = () -> {
                ready.countDown();
                start.await();
                try {
                    processingService.resolve(finance, discrepancy, "RESOLVED", "Approved by finance");
                    return true;
                } catch (InvoiceRuleException | IllegalStateException expected) {
                    return false;
                }
            };
            Future<Boolean> f1 = executor.submit(attempt);
            Future<Boolean> f2 = executor.submit(attempt);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS));

            Integer auditCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit_events WHERE entity_type = 'INVOICE' AND entity_id = ? AND action = 'DISCREPANCY_RESOLVED'",
                    Integer.class, invoice);
            assertEquals(1, auditCount);
        } finally {
            executor.shutdownNow();
            new TransactionTemplate(txManager).executeWithoutResult(tx -> {
                jdbc.update("DELETE FROM invoice_discrepancies WHERE id = ?", discrepancy);
                jdbc.update("DELETE FROM invoices WHERE id = ?", invoice);
            });
            cleanupPoGraph(po, pr, vendor, finance, requester, manager);
        }
    }

    @Test
    void concurrentPoReplacementAllowsOnlyOneActiveReplacement() throws Exception {
        UUID finance = UUID.randomUUID(), requester = UUID.randomUUID(), manager = UUID.randomUUID();
        UUID vendor = UUID.randomUUID(), pr = UUID.randomUUID(), prItem = UUID.randomUUID(), cancelledPo = UUID.randomUUID();

        new TransactionTemplate(txManager).executeWithoutResult(tx -> {
            insertUser(finance, "FINANCE");
            insertUser(requester, "EMPLOYEE");
            insertUser(manager, "MANAGER");
            jdbc.update("INSERT INTO vendors(id,company_name,email) VALUES (?,?,?)",
                    vendor, "Repl Vendor", vendor + "@test.invalid");
            jdbc.update("INSERT INTO purchase_requests(id,request_number,requested_by,assigned_manager_id,vendor_id,title,reason,required_date,status) VALUES (?,?,?,?,?,?,?,?,?)",
                    pr, "PR-" + pr, requester, manager, vendor, "Goods", "Need", LocalDate.now(), "APPROVED");
            jdbc.update("INSERT INTO purchase_request_items(id,purchase_request_id,item_name,quantity,estimated_unit_price,estimated_line_total) VALUES (?,?,?,?,?,?)",
                    prItem, pr, "Laptop", BigDecimal.ONE, new BigDecimal("100.00"), new BigDecimal("100.00"));
            jdbc.update("INSERT INTO purchase_orders(id,po_number,purchase_request_id,vendor_id,created_by,order_date,subtotal,tax_amount,total_amount,status) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    cancelledPo, "PO-" + cancelledPo, pr, vendor, finance, LocalDate.now(),
                    new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"), "CANCELLED");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2), start = new CountDownLatch(1);
        try {
            Callable<Boolean> attempt = () -> {
                ready.countDown();
                start.await();
                try {
                    poService.create(finance, new PurchaseOrderRequest(
                            pr, vendor, LocalDate.now(),
                            List.of(new PurchaseOrderItemRequest(prItem, new BigDecimal("100.00"), BigDecimal.ZERO)),
                            cancelledPo));
                    return true;
                } catch (PurchaseOrderStateException expected) {
                    return false;
                }
            };
            Future<Boolean> f1 = executor.submit(attempt);
            Future<Boolean> f2 = executor.submit(attempt);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS));

            Integer activeCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM purchase_orders WHERE purchase_request_id = ? AND status <> 'CANCELLED'",
                    Integer.class, pr);
            assertEquals(1, activeCount);
        } finally {
            executor.shutdownNow();
            new TransactionTemplate(txManager).executeWithoutResult(tx -> {
                jdbc.update("DELETE FROM purchase_orders WHERE purchase_request_id = ?", pr);
                jdbc.update("DELETE FROM purchase_request_items WHERE purchase_request_id = ?", pr);
            });
            cleanupPoGraph(cancelledPo, pr, vendor, finance, requester, manager);
        }
    }

    @Test
    void concurrentSystemSettingUpdatesSerializeAndKeepCacheConsistentWithDatabase() throws Exception {
        UUID admin = UUID.randomUUID();
        BigDecimal original = settingsService.getRoundingToleranceInr();
        new TransactionTemplate(txManager).executeWithoutResult(tx -> insertUser(admin, "ADMIN"));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2), start = new CountDownLatch(1);
        try {
            Callable<Boolean> u1 = () -> {
                ready.countDown();
                start.await();
                settingsService.updateSetting(admin, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR, "1.25");
                return true;
            };
            Callable<Boolean> u2 = () -> {
                ready.countDown();
                start.await();
                settingsService.updateSetting(admin, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR, "2.50");
                return true;
            };
            Future<Boolean> f1 = executor.submit(u1);
            Future<Boolean> f2 = executor.submit(u2);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(f1.get(10, TimeUnit.SECONDS));
            assertTrue(f2.get(10, TimeUnit.SECONDS));

            BigDecimal dbValue = jdbc.queryForObject(
                    "SELECT numeric_value FROM system_settings WHERE setting_key = ?",
                    BigDecimal.class, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR);
            assertEquals(0, dbValue.compareTo(settingsService.getRoundingToleranceInr()));
        } finally {
            executor.shutdownNow();
            new TransactionTemplate(txManager).executeWithoutResult(tx -> {
                jdbc.update("UPDATE system_settings SET numeric_value = ?, updated_by = NULL WHERE setting_key = ?",
                        original, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR);
                jdbc.update("DELETE FROM users WHERE id = ?", admin);
            });
            settingsService.evictCache();
        }
    }

    @Test
    void concurrentInvoiceProcessingEnforcesCumulativePoTotalAcrossInvoices() throws Exception {
        UUID finance = UUID.randomUUID(), requester = UUID.randomUUID(), manager = UUID.randomUUID();
        UUID vendor = UUID.randomUUID(), pr = UUID.randomUUID(), po = UUID.randomUUID();
        UUID inv1 = UUID.randomUUID(), inv2 = UUID.randomUUID();
        String poNumber = "PO-CUM-" + UUID.randomUUID().toString().substring(0, 8);

        new TransactionTemplate(txManager).executeWithoutResult(tx -> {
            insertUser(finance, "FINANCE");
            insertUser(requester, "EMPLOYEE");
            insertUser(manager, "MANAGER");
            jdbc.update("INSERT INTO vendors(id,company_name,email) VALUES (?,?,?)",
                    vendor, "Cum Vendor", vendor + "@test.invalid");
            jdbc.update("INSERT INTO purchase_requests(id,request_number,requested_by,assigned_manager_id,vendor_id,title,reason,required_date,status) VALUES (?,?,?,?,?,?,?,?,?)",
                    pr, "PR-" + pr, requester, manager, vendor, "Goods", "Need", LocalDate.now(), "APPROVED");
            jdbc.update("INSERT INTO purchase_orders(id,po_number,purchase_request_id,vendor_id,created_by,order_date,subtotal,tax_amount,total_amount,status) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    po, poNumber, pr, vendor, finance, LocalDate.now(),
                    new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"), "SENT");
        });

        var pdf1 = new MockMultipartFile("file", "i1.pdf", "application/pdf", "%PDF-1.4\n1".getBytes(StandardCharsets.US_ASCII));
        var pdf2 = new MockMultipartFile("file", "i2.pdf", "application/pdf", "%PDF-1.4\n2".getBytes(StandardCharsets.US_ASCII));
        var r1 = invoiceService.register(finance, new InvoiceRequest("INV-C1-" + inv1, po, LocalDate.now(), null, new BigDecimal("60.00"), BigDecimal.ZERO), pdf1);
        var r2 = invoiceService.register(finance, new InvoiceRequest("INV-C2-" + inv2, po, LocalDate.now(), null, new BigDecimal("60.00"), BigDecimal.ZERO), pdf2);

        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData(
                "INV-C", LocalDate.now(), null, "Cum Vendor", null,
                poNumber, "INR", new BigDecimal("60.00"), BigDecimal.ZERO, new BigDecimal("60.00"), List.of()));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2), start = new CountDownLatch(1);
        try {
            Callable<Void> p1 = () -> { ready.countDown(); start.await(); processingService.process(finance, r1.id()); return null; };
            Callable<Void> p2 = () -> { ready.countDown(); start.await(); processingService.process(finance, r2.id()); return null; };
            Future<Void> f1 = executor.submit(p1);
            Future<Void> f2 = executor.submit(p2);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            f1.get(10, TimeUnit.SECONDS);
            f2.get(10, TimeUnit.SECONDS);

            long totalDiscrepancies = discrepancyRepository.findByInvoiceIdOrderByCreatedAt(r1.id()).size()
                    + discrepancyRepository.findByInvoiceIdOrderByCreatedAt(r2.id()).size();
            assertTrue(totalDiscrepancies >= 1, "Expected cumulative matching to flag over-billing discrepancy");
        } finally {
            executor.shutdownNow();
            new TransactionTemplate(txManager).executeWithoutResult(tx -> {
                jdbc.update("DELETE FROM invoice_discrepancies WHERE invoice_id IN (?, ?)", r1.id(), r2.id());
                jdbc.update("DELETE FROM invoice_extractions WHERE invoice_id IN (?, ?)", r1.id(), r2.id());
                jdbc.update("DELETE FROM invoices WHERE id IN (?, ?)", r1.id(), r2.id());
            });
            cleanupPoGraph(po, pr, vendor, finance, requester, manager);
        }
    }

    private void insertUser(UUID id, String role) {
        jdbc.update("INSERT INTO users(id,full_name,email,password_hash,role,active) VALUES (?,?,?,?,?,TRUE)",
                id, role + " User", id + "@test.invalid", "test", role);
    }

    private void cleanupPoGraph(UUID po, UUID pr, UUID vendor, UUID finance, UUID requester, UUID manager) {
        new TransactionTemplate(txManager).executeWithoutResult(tx -> {
            jdbc.update("DELETE FROM invoices WHERE purchase_order_id = ?", po);
            jdbc.update("DELETE FROM purchase_orders WHERE id = ?", po);
            jdbc.update("DELETE FROM purchase_requests WHERE id = ?", pr);
            jdbc.update("DELETE FROM vendors WHERE id = ?", vendor);
            jdbc.update("DELETE FROM users WHERE id IN (?,?,?)", finance, requester, manager);
        });
    }
}
