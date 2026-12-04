package com.procureflow.invoice.processing;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.FileStorageService;
import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderItem;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.vendor.Vendor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

class InvoiceProcessingServiceTest {
    private final UUID financeId = UUID.randomUUID();
    private final UUID invoiceId = UUID.randomUUID();
    private final UUID poId = UUID.randomUUID();
    private final UUID poItemId = UUID.randomUUID();
    private final UUID discrepancyId = UUID.randomUUID();

    private InvoiceRepository invoices;
    private InvoiceExtractionRepository extractions;
    private InvoiceExtractedItemRepository extractedItems;
    private InvoiceDiscrepancyRepository discrepancies;
    private PurchaseOrderRepository purchaseOrders;
    private EmployeeRepository employees;
    private FileStorageService storage;
    private GeminiInvoiceExtractor gemini;
    private InvoiceProcessingStateService stateService;
    private InvoiceProcessingService service;
    private Invoice invoice;
    private PurchaseOrder po;
    private PurchaseOrderItem poItem;
    private Vendor vendor;

    @BeforeEach
    void setUp() throws Exception {
        invoices = mock(InvoiceRepository.class);
        extractions = mock(InvoiceExtractionRepository.class);
        extractedItems = mock(InvoiceExtractedItemRepository.class);
        discrepancies = mock(InvoiceDiscrepancyRepository.class);
        purchaseOrders = mock(PurchaseOrderRepository.class);
        employees = mock(EmployeeRepository.class);
        storage = mock(FileStorageService.class);
        gemini = mock(GeminiInvoiceExtractor.class);
        AuditService audit = mock(AuditService.class);
        MoneyComparison moneyComparison = new MoneyComparison(new BigDecimal("0.50"));

        stateService = new InvoiceProcessingStateService(
                invoices, extractions, extractedItems, discrepancies, purchaseOrders, employees, audit, moneyComparison);
        service = new InvoiceProcessingService(
                extractions, discrepancies, employees, storage, gemini, stateService, audit);

        invoice = mock(Invoice.class);
        po = mock(PurchaseOrder.class);
        vendor = mock(Vendor.class);
        poItem = mock(PurchaseOrderItem.class);

        when(employees.existsByIdAndRoleAndActiveTrue(financeId, EmployeeRole.FINANCE)).thenReturn(true);
        when(invoices.findById(invoiceId)).thenReturn(Optional.of(invoice));
        when(invoice.getId()).thenReturn(invoiceId);
        when(invoice.getPurchaseOrderId()).thenReturn(poId);
        when(invoice.getFileReference()).thenReturn("pdf-key");
        when(invoice.getInvoiceAmount()).thenReturn(money("100.00"));
        when(invoice.getStatus()).thenReturn(InvoiceStatus.RECEIVED);
        when(purchaseOrders.findByIdForUpdate(poId)).thenReturn(Optional.of(po));
        when(po.getId()).thenReturn(poId);
        when(po.getPoNumber()).thenReturn("PO-1");
        when(po.getVendorName()).thenReturn("Acme Ltd");
        when(po.getVendor()).thenReturn(vendor);
        when(vendor.getGstin()).thenReturn("GSTIN1");
        when(po.getTotalAmount()).thenReturn(money("100.00"));
        when(po.getTaxAmount()).thenReturn(money("10.00"));
        when(poItem.getId()).thenReturn(poItemId);
        when(poItem.getItemName()).thenReturn("Paper");
        when(poItem.getDescription()).thenReturn("Paper");
        when(poItem.getQuantity()).thenReturn(money("2.00"));
        when(poItem.getUnitPrice()).thenReturn(money("45.00"));
        when(poItem.getTaxRate()).thenReturn(new BigDecimal("11.11"));
        when(poItem.getLineTotal()).thenReturn(money("100.00"));
        when(po.getItems()).thenReturn(List.of(poItem));
        when(storage.load("pdf-key")).thenReturn(new ByteArrayResource(new byte[]{1, 2, 3}));
        when(extractions.findByInvoiceIdForUpdate(invoiceId)).thenReturn(Optional.empty());
        when(extractions.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(discrepancies.saveAll(anyIterable())).thenAnswer(call -> call.getArgument(0));
        when(extractedItems.sumBilledQuantityForPoItem(poItemId, invoiceId)).thenReturn(BigDecimal.ZERO);
        when(extractions.sumExtractedTotalsForPo(poId, invoiceId)).thenReturn(BigDecimal.ZERO);
        when(extractions.sumExtractedTaxesForPo(poId, invoiceId)).thenReturn(BigDecimal.ZERO);
    }

    @Test
    void successfulMatchCreatesNoDiscrepancies() throws Exception {
        InvoiceExtraction state = new InvoiceExtraction(invoiceId);
        when(extractions.findByInvoiceIdForUpdate(invoiceId))
                .thenReturn(Optional.empty(), Optional.of(state));
        when(extractions.saveAndFlush(any())).thenAnswer(call -> {
            InvoiceExtraction arg = call.getArgument(0);
            when(extractions.findByInvoiceIdForUpdate(invoiceId)).thenReturn(Optional.of(arg));
            return arg;
        });
        when(gemini.extract(any())).thenReturn(data("Acme Ltd", "PO-1", "INR", "100.00", "10.00"));

        var result = service.process(financeId, invoiceId);

        assertEquals(ExtractionStatus.MATCHED, result.getStatus());
        verify(discrepancies, never()).saveAll(anyIterable());
    }

    @Test
    void flagsVendorPoAndAmountMismatch() throws Exception {
        setupStatefulExtractionMock();
        when(gemini.extract(any())).thenReturn(data("Other Ltd", "PO-OTHER", "INR", "120.00", "10.00"));

        service.process(financeId, invoiceId);

        var captured = captureSavedDiscrepancies();
        assertTrue(hasType(captured, "VENDOR_MISMATCH"));
        assertTrue(hasType(captured, "PO_NUMBER_MISMATCH"));
        assertTrue(hasType(captured, "INVOICE_AMOUNT_MISMATCH"));
        assertTrue(hasType(captured, "EXCEEDS_PO_BALANCE"));
    }

    @Test
    void missingFieldsAreUnverifiableRatherThanMatches() throws Exception {
        setupStatefulExtractionMock();
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData(null, null, null, null, null,
                null, null, null, null, null, List.of()));

        service.process(financeId, invoiceId);

        var captured = captureSavedDiscrepancies();
        assertTrue(hasType(captured, "UNVERIFIABLE_VENDOR_MISMATCH"));
        assertTrue(hasType(captured, "UNVERIFIABLE_PO_NUMBER_MISMATCH"));
        assertTrue(hasType(captured, "UNVERIFIABLE_TOTAL"));
        assertTrue(hasType(captured, "UNVERIFIABLE_TAX"));
        assertTrue(hasType(captured, "UNVERIFIABLE_LINE_ITEMS"));
    }

    @Test
    void permitsPartialInvoicesButFlagsCumulativeOverbilling() throws Exception {
        setupStatefulExtractionMock();
        when(invoice.getInvoiceAmount()).thenReturn(money("60.00"));
        when(extractions.sumExtractedTotalsForPo(poId, invoiceId)).thenReturn(money("40.00"));
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData("INV", LocalDate.of(2026, 1, 1), null,
                "Acme Ltd", "GSTIN1", "PO-1", "INR", money("54.00"), money("6.00"), money("60.00"),
                List.of(new InvoiceExtractionData.LineItem("Paper", money("1.20"), money("45.00"),
                        new BigDecimal("11.11"), money("60.00")))));

        assertEquals(ExtractionStatus.MATCHED, service.process(financeId, invoiceId).getStatus());

        // Second invoice against the same PO where 60.00 was already billed
        setupStatefulExtractionMock();
        when(extractions.sumExtractedTotalsForPo(poId, invoiceId)).thenReturn(money("60.00"));
        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, service.process(financeId, invoiceId).getStatus());
        assertTrue(hasType(captureSavedDiscrepancies(), "EXCEEDS_PO_BALANCE"));
    }

    @Test
    void roundingToleranceToleratesMinorPaiseVarianceButFlagsMeaningfulVarianceAndStrictOverbilling() throws Exception {
        setupStatefulExtractionMock();
        when(po.getTotalAmount()).thenReturn(money("105.00"));
        when(invoice.getInvoiceAmount()).thenReturn(money("100.30"));
        // 0.30 diff on unitPrice/lineTotal/invoiceAmount is within 0.50 tolerance -> MATCHED
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData("INV", LocalDate.of(2026, 1, 1), null,
                "Acme Ltd", "GSTIN1", "PO-1", "INR", money("90.00"), money("10.00"), money("100.00"),
                List.of(new InvoiceExtractionData.LineItem("Paper", money("2.00"), money("45.20"),
                        new BigDecimal("11.11"), money("100.30")))));
        assertEquals(ExtractionStatus.MATCHED, service.process(financeId, invoiceId).getStatus());

        // Strict overbilling past PO total (100.20 > 100.00) is NOT hidden by 0.50 tolerance
        setupStatefulExtractionMock();
        when(po.getTotalAmount()).thenReturn(money("100.00"));
        when(invoice.getInvoiceAmount()).thenReturn(money("100.20"));
        when(gemini.extract(any())).thenReturn(data("Acme Ltd", "PO-1", "INR", "100.20", "10.00"));
        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, service.process(financeId, invoiceId).getStatus());
        assertTrue(hasType(captureSavedDiscrepancies(), "EXCEEDS_PO_BALANCE"));
    }

    @Test
    void cumulativeLineItemQuantityOverrunFlaggedAcrossPartialAndDuplicateLines() throws Exception {
        setupStatefulExtractionMock();
        when(extractedItems.sumBilledQuantityForPoItem(poItemId, invoiceId)).thenReturn(money("1.50"));
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData("INV", LocalDate.of(2026, 1, 1), null,
                "Acme Ltd", "GSTIN1", "PO-1", "INR", money("90.00"), money("10.00"), money("100.00"),
                List.of(
                        new InvoiceExtractionData.LineItem("Paper", money("0.50"), money("45.00"),
                                new BigDecimal("11.11"), money("25.00")),
                        new InvoiceExtractionData.LineItem("Paper", money("0.50"), money("45.00"),
                                new BigDecimal("11.11"), money("25.00")))));

        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, service.process(financeId, invoiceId).getStatus());
        assertTrue(hasType(captureSavedDiscrepancies(), "QUANTITY_OVERRUN"));
    }

    @Test
    void refusesDuplicateProcessingOfAnInvoiceAlreadyInFlight() {
        InvoiceExtraction running = new InvoiceExtraction(invoiceId);
        running.start();
        when(extractions.findByInvoiceIdForUpdate(invoiceId)).thenReturn(Optional.of(running));

        assertThrows(InvoiceRuleException.class, () -> service.process(financeId, invoiceId));
        verifyNoInteractions(gemini);
        verify(extractions, never()).saveAndFlush(any());
    }

    @Test
    void concurrentCallsForOneInvoiceOnlyRunExtractionAndMatchingOnce() throws Exception {
        InvoiceExtraction sharedState = new InvoiceExtraction(invoiceId);
        when(extractions.findByInvoiceIdForUpdate(invoiceId)).thenAnswer(inv -> {
            synchronized (sharedState) {
                return Optional.of(sharedState);
            }
        });
        CountDownLatch geminiStarted = new CountDownLatch(1);
        CountDownLatch allowGeminiToFinish = new CountDownLatch(1);
        when(gemini.extract(any())).thenAnswer(call -> {
            geminiStarted.countDown();
            assertTrue(allowGeminiToFinish.await(5, TimeUnit.SECONDS));
            return data("Acme Ltd", "PO-1", "INR", "100.00", "10.00");
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<InvoiceExtraction> first = executor.submit(() -> service.process(financeId, invoiceId));
            assertTrue(geminiStarted.await(5, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class,
                    () -> executor.submit(() -> service.process(financeId, invoiceId)).get());
            allowGeminiToFinish.countDown();
            assertEquals(ExtractionStatus.MATCHED, first.get(5, TimeUnit.SECONDS).getStatus());
            verify(gemini, times(1)).extract(any());
        } finally {
            allowGeminiToFinish.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void handlesGeminiFailureAndAllowsRetry() throws Exception {
        InvoiceExtraction state = setupStatefulExtractionMock();
        when(gemini.extract(any()))
                .thenThrow(new IllegalStateException("remote failure"))
                .thenReturn(data("Acme Ltd", "PO-1", "INR", "100.00", "10.00"));

        assertThrows(InvoiceRuleException.class, () -> service.process(financeId, invoiceId));
        assertEquals(ExtractionStatus.EXTRACTION_FAILED, state.getStatus());

        assertEquals(ExtractionStatus.MATCHED, service.process(financeId, invoiceId).getStatus());
        assertEquals(2, state.getAttempts());
    }

    @Test
    void resolvingAllDiscrepanciesTransitionsExtractionToResolved() throws Exception {
        InvoiceExtraction state = setupStatefulExtractionMock();
        when(gemini.extract(any())).thenReturn(data("Other Ltd", "PO-1", "INR", "100.00", "10.00"));
        service.process(financeId, invoiceId);
        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, state.getStatus());

        InvoiceDiscrepancy open = new InvoiceDiscrepancy(invoiceId, "VENDOR_MISMATCH", "Acme Ltd", "Other Ltd", "vendor");
        when(discrepancies.findByIdForUpdate(discrepancyId)).thenReturn(Optional.of(open));
        when(discrepancies.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(discrepancies.existsByInvoiceIdAndStatus(invoiceId, "OPEN")).thenReturn(false);

        var resolved = service.resolve(financeId, discrepancyId, "RESOLVED", "Approved documented variance");
        assertEquals("RESOLVED", resolved.getStatus());
        assertEquals(ExtractionStatus.RESOLVED, state.getStatus());
    }

    @Test
    void resolvesAndDismissesWithNotesWithoutChangingExtractedJson() throws Exception {
        InvoiceExtraction extraction = setupStatefulExtractionMock();
        when(gemini.extract(any())).thenReturn(data("Acme Ltd", "PO-1", "INR", "100.00", "10.00"));
        service.process(financeId, invoiceId);
        String savedJson = extraction.getExtractedJson();

        InvoiceDiscrepancy open = new InvoiceDiscrepancy(invoiceId, "PRICE_VARIANCE", "10", "11", "price");
        when(discrepancies.findByIdForUpdate(discrepancyId)).thenReturn(Optional.of(open));
        when(discrepancies.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(discrepancies.existsByInvoiceIdAndStatus(invoiceId, "OPEN")).thenReturn(true);

        var resolved = service.resolve(financeId, discrepancyId, "RESOLVED", "Approved documented variance");
        assertEquals("RESOLVED", resolved.getStatus());
        assertNotNull(resolved.getResolvedAt());
        assertEquals(savedJson, extraction.getExtractedJson());

        InvoiceDiscrepancy second = new InvoiceDiscrepancy(invoiceId, "TAX_MISMATCH", "10", "12", "tax");
        UUID secondId = UUID.randomUUID();
        when(discrepancies.findByIdForUpdate(secondId)).thenReturn(Optional.of(second));
        assertEquals("DISMISSED",
                service.resolve(financeId, secondId, "DISMISSED", "Reviewed and dismissed").getStatus());
        assertThrows(InvoiceRuleException.class, () -> service.resolve(financeId, secondId, "DISMISSED", " "));
        assertThrows(InvoiceRuleException.class, () -> service.resolve(financeId, secondId, "OPEN", "note"));
        assertThrows(IllegalStateException.class, () -> service.resolve(financeId, secondId, "RESOLVED", "Second close"));
    }

    @Test
    void malformedGeminiJsonIsRecordedAsFailedAndCanBeRetried() throws Exception {
        InvoiceExtraction state = setupStatefulExtractionMock();
        when(gemini.extract(any()))
                .thenThrow(new IllegalArgumentException("malformed response"))
                .thenReturn(data("Acme Ltd", "PO-1", "INR", "100.00", "10.00"));

        assertThrows(InvoiceRuleException.class, () -> service.process(financeId, invoiceId));
        assertEquals(ExtractionStatus.EXTRACTION_FAILED, state.getStatus());

        assertEquals(ExtractionStatus.MATCHED, service.process(financeId, invoiceId).getStatus());
    }

    private InvoiceExtraction setupStatefulExtractionMock() {
        reset(discrepancies);
        when(discrepancies.saveAll(anyIterable())).thenAnswer(call -> call.getArgument(0));
        InvoiceExtraction state = new InvoiceExtraction(invoiceId);
        when(extractions.findByInvoiceIdForUpdate(invoiceId)).thenReturn(Optional.of(state));
        return state;
    }

    private InvoiceExtractionData data(String vendorName, String poNumber, String currency, String total, String tax) {
        return new InvoiceExtractionData("INV", LocalDate.of(2026, 1, 1), null, vendorName, "GSTIN1", poNumber,
                currency, money("90.00"), money(tax), money(total), List.of(new InvoiceExtractionData.LineItem(
                "Paper", money("2.00"), money("45.00"), new BigDecimal("11.11"), money("100.00"))));
    }

    @SuppressWarnings("unchecked")
    private List<InvoiceDiscrepancy> captureSavedDiscrepancies() {
        org.mockito.ArgumentCaptor<Iterable<InvoiceDiscrepancy>> captor =
                (org.mockito.ArgumentCaptor) org.mockito.ArgumentCaptor.forClass(Iterable.class);
        verify(discrepancies, atLeastOnce()).saveAll(captor.capture());
        List<InvoiceDiscrepancy> result = new ArrayList<>();
        captor.getValue().forEach(result::add);
        return result;
    }

    private boolean hasType(Iterable<InvoiceDiscrepancy> rows, String type) {
        for (var row : rows) {
            if (row.getType().equals(type)) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
