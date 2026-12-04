package com.procureflow.invoice.processing;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.InvoiceService;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.exception.InvoiceRuleException;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class InvoiceProcessingPersistenceTest {
    @TempDir
    static Path tempStorage;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> UUID.randomUUID().toString() + UUID.randomUUID());
    }

    @Autowired private EmployeeRepository employees;
    @Autowired private VendorRepository vendors;
    @Autowired private PurchaseRequestRepository requests;
    @Autowired private PurchaseOrderRepository orders;
    @Autowired private InvoiceService invoiceService;
    @Autowired private InvoiceProcessingService processingService;
    @Autowired private InvoiceExtractionRepository extractions;
    @Autowired private InvoiceExtractedItemRepository extractedItems;
    @Autowired private InvoiceDiscrepancyRepository discrepancies;

    @MockitoBean
    private GeminiInvoiceExtractor gemini;

    @Test
    void failedExtractionPersistsFailureStateAndAllowsCleanRetry() throws Exception {
        Fixture f = createSentPoFixture("300.00", "3.00", "100.00");
        UUID invId = registerInvoice(f.financeId(), f.po(), "INV-FAIL-" + UUID.randomUUID(), "100.00");

        when(gemini.extract(any()))
                .thenThrow(new IllegalStateException("Gemini unavailable"))
                .thenReturn(extractionData(f, "100.00", "1.00", "100.00"));

        assertThrows(InvoiceRuleException.class, () -> processingService.process(f.financeId(), invId));

        InvoiceExtraction failed = extractions.findByInvoiceId(invId).orElseThrow();
        assertEquals(ExtractionStatus.EXTRACTION_FAILED, failed.getStatus());
        assertEquals(1, failed.getAttempts());
        assertNotNull(failed.getErrorMessage());
        assertNotNull(failed.getCompletedAt());

        InvoiceExtraction retried = processingService.process(f.financeId(), invId);
        assertEquals(ExtractionStatus.MATCHED, retried.getStatus());
        assertEquals(2, retried.getAttempts());
        assertNull(retried.getErrorMessage());
        assertEquals(failed.getId(), retried.getId());
    }

    @Test
    void cumulativeMatchingTracksPoBalanceAndLineItemQuantitiesAcrossInvoices() throws Exception {
        Fixture f = createSentPoFixture("300.00", "3.00", "100.00");
        UUID inv1Id = registerInvoice(f.financeId(), f.po(), "INV-P1-" + UUID.randomUUID(), "200.00");
        UUID inv2Id = registerInvoice(f.financeId(), f.po(), "INV-P2-" + UUID.randomUUID(), "200.00");

        when(gemini.extract(any()))
                .thenReturn(extractionData(f, "200.00", "2.00", "100.00"))
                .thenReturn(extractionData(f, "200.00", "2.00", "100.00"));

        InvoiceExtraction ext1 = processingService.process(f.financeId(), inv1Id);
        assertEquals(ExtractionStatus.MATCHED, ext1.getStatus());
        assertEquals(1, extractedItems.findByExtractionId(ext1.getId()).size());
        assertEquals(f.po().getItems().getFirst().getId(),
                extractedItems.findByExtractionId(ext1.getId()).getFirst().getPurchaseOrderItemId());

        InvoiceExtraction ext2 = processingService.process(f.financeId(), inv2Id);
        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, ext2.getStatus());
        var disc2 = discrepancies.findByInvoiceIdOrderByCreatedAt(inv2Id);
        assertTrue(disc2.stream().anyMatch(d -> "EXCEEDS_PO_BALANCE".equals(d.getType())));
        assertTrue(disc2.stream().anyMatch(d -> "QUANTITY_OVERRUN".equals(d.getType())));
    }

    @Test
    void concurrentProcessingAgainstSamePoPreventsDoubleConsumptionOfBalance() throws Exception {
        Fixture f = createSentPoFixture("300.00", "3.00", "100.00");
        UUID invA = registerInvoice(f.financeId(), f.po(), "INV-CA-" + UUID.randomUUID(), "200.00");
        UUID invB = registerInvoice(f.financeId(), f.po(), "INV-CB-" + UUID.randomUUID(), "200.00");

        CountDownLatch bothExtracted = new CountDownLatch(2);
        when(gemini.extract(any())).thenAnswer(call -> {
            bothExtracted.countDown();
            assertTrue(bothExtracted.await(5, TimeUnit.SECONDS));
            return extractionData(f, "200.00", "2.00", "100.00");
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<InvoiceExtraction> resA = pool.submit(() -> processingService.process(f.financeId(), invA));
            Future<InvoiceExtraction> resB = pool.submit(() -> processingService.process(f.financeId(), invB));
            InvoiceExtraction a = resA.get(15, TimeUnit.SECONDS);
            InvoiceExtraction b = resB.get(15, TimeUnit.SECONDS);
            List<ExtractionStatus> statuses = List.of(a.getStatus(), b.getStatus());
            assertTrue(statuses.contains(ExtractionStatus.MATCHED));
            assertTrue(statuses.contains(ExtractionStatus.DISCREPANCY_FOUND));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void invoiceVerificationRejectsOpenDiscrepanciesAndSucceedsOnceAllResolved() throws Exception {
        Fixture f = createSentPoFixture("100.00", "1.00", "100.00");
        UUID invId = registerInvoice(f.financeId(), f.po(), "INV-VER-" + UUID.randomUUID(), "100.00");

        // Price variance (95 vs 100) + line total mismatch (95 != 100) -> 2 OPEN discrepancies
        when(gemini.extract(any())).thenReturn(extractionData(f, "100.00", "1.00", "95.00"));
        InvoiceExtraction ext = processingService.process(f.financeId(), invId);
        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, ext.getStatus());

        invoiceService.updateStatus(f.financeId(), invId, InvoiceStatus.UNDER_REVIEW);
        assertThrows(InvoiceRuleException.class,
                () -> invoiceService.updateStatus(f.financeId(), invId, InvoiceStatus.VERIFIED));

        var openRows = discrepancies.findByInvoiceIdOrderByCreatedAt(invId);
        assertFalse(openRows.isEmpty());
        for (InvoiceDiscrepancy row : openRows) {
            processingService.resolve(f.financeId(), row.getId(), "RESOLVED", "Approved in test");
        }

        assertEquals(ExtractionStatus.RESOLVED, extractions.findByInvoiceId(invId).orElseThrow().getStatus());
        var verified = invoiceService.updateStatus(f.financeId(), invId, InvoiceStatus.VERIFIED);
        assertEquals(InvoiceStatus.VERIFIED, verified.status());
    }

    private UUID registerInvoice(UUID financeId, PurchaseOrder po, String invoiceNumber, String amount) {
        var pdf = new MockMultipartFile("file", "inv.pdf", "application/pdf",
                "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII));
        return invoiceService.register(financeId,
                new InvoiceRequest(invoiceNumber, po.getId(), LocalDate.now(), null, new BigDecimal(amount), BigDecimal.ZERO),
                pdf).id();
    }

    private InvoiceExtractionData extractionData(Fixture f, String total, String qty, String unitPrice) {
        BigDecimal q = new BigDecimal(qty);
        BigDecimal up = new BigDecimal(unitPrice);
        BigDecimal lineTotal = q.multiply(up).setScale(2, java.math.RoundingMode.HALF_UP);
        return new InvoiceExtractionData("INV", LocalDate.now(), null, f.vendorName(),
                f.gstin(), f.poNumber(), "INR",
                new BigDecimal(total), BigDecimal.ZERO, new BigDecimal(total),
                List.of(new InvoiceExtractionData.LineItem("Item A", q, up, BigDecimal.ZERO, lineTotal)));
    }

    private Fixture createSentPoFixture(String total, String qty, String unitPrice) {
        Employee mgr = employees.saveAndFlush(new Employee(UUID.randomUUID(), "Mgr",
                "mgr-" + UUID.randomUUID() + "@example.test", "hash", EmployeeRole.MANAGER, null));
        Employee emp = employees.saveAndFlush(new Employee(UUID.randomUUID(), "Emp",
                "emp-" + UUID.randomUUID() + "@example.test", "hash", mgr.getId()));
        Employee fin = employees.saveAndFlush(new Employee(UUID.randomUUID(), "Fin",
                "fin-" + UUID.randomUUID() + "@example.test", "hash", EmployeeRole.FINANCE, null));
        String vendorName = "Vendor " + UUID.randomUUID();
        Vendor v = vendors.saveAndFlush(new Vendor(UUID.randomUUID(), vendorName, null,
                "v-" + UUID.randomUUID() + "@example.test", null, null, null, null, null, null));
        PurchaseRequest pr = requests.saveAndFlush(new PurchaseRequest(UUID.randomUUID(),
                "PR-P-" + UUID.randomUUID(), emp, mgr, v, "Need", "Reason", LocalDate.now().plusDays(5),
                List.of(new PurchaseRequest.PurchaseRequestItemData("Item A", null,
                        new BigDecimal(qty), new BigDecimal(unitPrice)))));
        String poNumber = "PO-P-" + UUID.randomUUID();
        PurchaseOrder po = new PurchaseOrder(UUID.randomUUID(), poNumber, pr, v, fin,
                LocalDate.now(),
                List.of(new PurchaseOrder.PurchaseOrderItemData("Item A", null,
                        new BigDecimal(qty), new BigDecimal(unitPrice), BigDecimal.ZERO,
                        BigDecimal.ZERO, new BigDecimal(total))),
                new BigDecimal(total), BigDecimal.ZERO, new BigDecimal(total));
        po.transitionTo(PurchaseOrderStatus.SENT);
        return new Fixture(fin.getId(), orders.saveAndFlush(po), poNumber, vendorName, v.getGstin());
    }

    private record Fixture(UUID financeId, PurchaseOrder po, String poNumber, String vendorName, String gstin) { }
}
