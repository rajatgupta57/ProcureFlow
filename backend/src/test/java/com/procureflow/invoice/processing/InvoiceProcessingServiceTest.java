package com.procureflow.invoice.processing;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.procureflow.employee.EmployeeRepository;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.FileStorageService;
import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderItem;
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
    private final UUID discrepancyId = UUID.randomUUID();
    private InvoiceRepository invoices;
    private InvoiceExtractionRepository extractions;
    private InvoiceDiscrepancyRepository discrepancies;
    private EmployeeRepository employees;
    private FileStorageService storage;
    private GeminiInvoiceExtractor gemini;
    private InvoiceProcessingService service;
    private Invoice invoice;
    private PurchaseOrder po;
    private Vendor vendor;

    @BeforeEach void setUp() throws Exception {
        invoices = mock(InvoiceRepository.class); extractions = mock(InvoiceExtractionRepository.class);
        discrepancies = mock(InvoiceDiscrepancyRepository.class); employees = mock(EmployeeRepository.class);
        storage = mock(FileStorageService.class); gemini = mock(GeminiInvoiceExtractor.class);
        service = new InvoiceProcessingService(invoices, extractions, discrepancies, employees, storage, gemini, mock(AuditService.class));
        invoice = mock(Invoice.class); po = mock(PurchaseOrder.class); vendor = mock(Vendor.class);
        when(employees.existsByIdAndRoleAndActiveTrue(financeId, EmployeeRole.FINANCE)).thenReturn(true);
        when(invoices.findById(invoiceId)).thenReturn(Optional.of(invoice));
        when(invoice.getId()).thenReturn(invoiceId); when(invoice.getFileReference()).thenReturn("pdf-key");
        when(invoice.getInvoiceAmount()).thenReturn(money("100"));
        when(invoice.getPurchaseOrderForProcessing()).thenReturn(po);
        when(po.getId()).thenReturn(poId); when(po.getPoNumber()).thenReturn("PO-1");
        when(po.getVendorName()).thenReturn("Acme Ltd"); when(po.getVendor()).thenReturn(vendor);
        when(vendor.getGstin()).thenReturn("GSTIN1");
        when(po.getTotalAmount()).thenReturn(money("100.00")); when(po.getTaxAmount()).thenReturn(money("10.00"));
        PurchaseOrderItem item = mock(PurchaseOrderItem.class);
        when(item.getItemName()).thenReturn("Paper"); when(item.getDescription()).thenReturn("Paper");
        when(item.getQuantity()).thenReturn(money("2")); when(item.getUnitPrice()).thenReturn(money("45"));
        when(item.getLineTotal()).thenReturn(money("100")); when(po.getItems()).thenReturn(List.of(item));
        when(storage.load("pdf-key")).thenReturn(new ByteArrayResource(new byte[]{1, 2, 3}));
        when(extractions.findByInvoiceId(invoiceId)).thenReturn(Optional.empty());
        when(extractions.save(any())).thenAnswer(call -> call.getArgument(0));
        when(extractions.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(discrepancies.saveAll(anyIterable())).thenAnswer(call -> call.getArgument(0));
        when(extractions.sumExtractedTotalsForPo(poId)).thenReturn(null);
    }

    @Test void successfulMatchCreatesNoDiscrepancies() throws Exception {
        when(gemini.extract(any())).thenReturn(data("Acme Ltd", "PO-1", "INR", "100", "10"));
        var result = service.process(financeId, invoiceId);
        assertEquals(ExtractionStatus.MATCHED, result.getStatus());
        verify(discrepancies).saveAll(argThat((Iterable<InvoiceDiscrepancy> rows) -> !rows.iterator().hasNext()));
    }

    @Test void flagsVendorPoAndAmountMismatch() throws Exception {
        when(gemini.extract(any())).thenReturn(data("Other Ltd", "PO-OTHER", "INR", "120", "10"));
        when(extractions.sumExtractedTotalsForPo(poId)).thenReturn(money("0"));
        service.process(financeId, invoiceId);
        var captured = captureSavedDiscrepancies();
        assertTrue(hasType(captured, "VENDOR_MISMATCH"));
        assertTrue(hasType(captured, "PO_NUMBER_MISMATCH"));
        assertTrue(hasType(captured, "INVOICE_AMOUNT_MISMATCH"));
        assertTrue(hasType(captured, "EXCEEDS_PO_BALANCE"));
    }

    @Test void missingFieldsAreUnverifiableRatherThanMatches() throws Exception {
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

    @Test void permitsPartialInvoicesButFlagsCumulativeOverbilling() throws Exception {
        when(invoice.getInvoiceAmount()).thenReturn(money("60"));
        when(extractions.sumExtractedTotalsForPo(poId)).thenReturn(money("40"));
        when(gemini.extract(any())).thenReturn(data("Acme Ltd", "PO-1", "INR", "60", "10"));
        assertEquals(ExtractionStatus.MATCHED, service.process(financeId, invoiceId).getStatus());
        verify(discrepancies).saveAll(argThat((Iterable<InvoiceDiscrepancy> rows) -> !hasType(rows, "EXCEEDS_PO_BALANCE")));

        reset(extractions, discrepancies); // isolate another invoice, keeping the same service and fixtures
        when(extractions.findByInvoiceId(invoiceId)).thenReturn(Optional.empty());
        when(extractions.save(any())).thenAnswer(call -> call.getArgument(0));
        when(extractions.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(extractions.sumExtractedTotalsForPo(poId)).thenReturn(money("60"));
        when(discrepancies.saveAll(anyIterable())).thenAnswer(call -> call.getArgument(0));
        when(gemini.extract(any())).thenReturn(data("Acme Ltd", "PO-1", "INR", "60", "10"));
        assertEquals(ExtractionStatus.DISCREPANCY_FOUND, service.process(financeId, invoiceId).getStatus());
        assertTrue(hasType(captureSavedDiscrepancies(), "EXCEEDS_PO_BALANCE"));
    }

    @Test void refusesDuplicateProcessingOfAnInvoiceAlreadyInFlight() {
        InvoiceExtraction running = new InvoiceExtraction(invoiceId); running.start();
        when(extractions.findByInvoiceId(invoiceId)).thenReturn(Optional.of(running));
        assertThrows(InvoiceRuleException.class, () -> service.process(financeId, invoiceId));
        verifyNoInteractions(gemini);
        verify(extractions, never()).saveAndFlush(any());
    }

    @Test void concurrentCallsForOneInvoiceOnlyRunExtractionAndMatchingOnce() throws Exception {
        InvoiceExtraction sharedState = new InvoiceExtraction(invoiceId);
        when(extractions.findByInvoiceId(invoiceId)).thenReturn(Optional.of(sharedState));
        CountDownLatch geminiStarted = new CountDownLatch(1);
        CountDownLatch allowGeminiToFinish = new CountDownLatch(1);
        when(gemini.extract(any())).thenAnswer(call -> {
            geminiStarted.countDown();
            assertTrue(allowGeminiToFinish.await(5, TimeUnit.SECONDS));
            return data("Acme Ltd", "PO-1", "INR", "100", "10");
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<InvoiceExtraction> first = executor.submit(() -> service.process(financeId, invoiceId));
            assertTrue(geminiStarted.await(5, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class, () -> executor.submit(() -> service.process(financeId, invoiceId)).get());
            allowGeminiToFinish.countDown();
            assertEquals(ExtractionStatus.MATCHED, first.get(5, TimeUnit.SECONDS).getStatus());
            verify(gemini, times(1)).extract(any());
            verify(discrepancies, times(1)).saveAll(anyIterable());
            assertEquals(1, captureSavedExtractions().stream().map(InvoiceExtraction::getId).distinct().count());
        } finally {
            allowGeminiToFinish.countDown();
            executor.shutdownNow();
        }
    }

    @Test void handlesGeminiFailureAndAllowsRetry() throws Exception {
        when(gemini.extract(any())).thenThrow(new IllegalStateException("remote failure"))
                .thenReturn(data("Acme Ltd", "PO-1", "INR", "100", "10"));
        assertThrows(InvoiceRuleException.class, () -> service.process(financeId, invoiceId));
        InvoiceExtraction retryState = captureSavedExtractions().getLast();
        assertEquals(ExtractionStatus.EXTRACTION_FAILED, retryState.getStatus());
        when(extractions.findByInvoiceId(invoiceId)).thenReturn(Optional.of(retryState));
        assertEquals(ExtractionStatus.MATCHED, service.process(financeId, invoiceId).getStatus());
        assertEquals(2, retryState.getAttempts());
    }

    @Test void resolvesAndDismissesWithNotesWithoutChangingExtractedJson() throws Exception {
        when(gemini.extract(any())).thenReturn(data("Acme Ltd", "PO-1", "INR", "100", "10"));
        InvoiceExtraction extraction = service.process(financeId, invoiceId);
        String savedJson = extraction.getExtractedJson();
        InvoiceDiscrepancy open = new InvoiceDiscrepancy(invoiceId, "PRICE_VARIANCE", "10", "11", "price");
        when(discrepancies.findById(discrepancyId)).thenReturn(Optional.of(open));
        when(discrepancies.save(any())).thenAnswer(call -> call.getArgument(0));
        var resolved = service.resolve(financeId, discrepancyId, "RESOLVED", "Approved documented variance");
        assertEquals("RESOLVED", resolved.getStatus()); assertNotNull(resolved.getResolvedAt());
        assertEquals(savedJson, extraction.getExtractedJson());

        InvoiceDiscrepancy second = new InvoiceDiscrepancy(invoiceId, "TAX_MISMATCH", "10", "12", "tax");
        UUID secondId = UUID.randomUUID(); when(discrepancies.findById(secondId)).thenReturn(Optional.of(second));
        assertEquals("DISMISSED", service.resolve(financeId, secondId, "DISMISSED", "Reviewed and dismissed").getStatus());
        assertThrows(InvoiceRuleException.class, () -> service.resolve(financeId, secondId, "DISMISSED", " "));
        assertThrows(InvoiceRuleException.class, () -> service.resolve(financeId, secondId, "OPEN", "note"));
        assertThrows(IllegalStateException.class, () -> service.resolve(financeId, secondId, "RESOLVED", "Second close"));
    }

    @Test void malformedGeminiJsonIsRecordedAsFailedAndCanBeRetried() throws Exception {
        when(gemini.extract(any())).thenThrow(new IllegalArgumentException("malformed response"))
                .thenReturn(data("Acme Ltd", "PO-1", "INR", "100", "10"));
        assertThrows(InvoiceRuleException.class, () -> service.process(financeId, invoiceId));
        InvoiceExtraction failed = captureSavedExtractions().getLast();
        when(extractions.findByInvoiceId(invoiceId)).thenReturn(Optional.of(failed));
        assertEquals(ExtractionStatus.MATCHED, service.process(financeId, invoiceId).getStatus());
    }

    private InvoiceExtractionData data(String vendorName, String poNumber, String currency, String total, String tax) {
        return new InvoiceExtractionData("INV", LocalDate.of(2026, 1, 1), null, vendorName, "GSTIN1", poNumber,
                currency, money("90"), money(tax), money(total), List.of(new InvoiceExtractionData.LineItem(
                "Paper", money("2"), money("45"), money("11.11"), money("100"))));
    }
    private List<InvoiceDiscrepancy> captureSavedDiscrepancies() {
        @SuppressWarnings("unchecked") org.mockito.ArgumentCaptor<Iterable<InvoiceDiscrepancy>> captor =
                (org.mockito.ArgumentCaptor) org.mockito.ArgumentCaptor.forClass(Iterable.class);
        verify(discrepancies).saveAll(captor.capture());
        List<InvoiceDiscrepancy> result = new ArrayList<>(); captor.getValue().forEach(result::add); return result;
    }
    private List<InvoiceExtraction> captureSavedExtractions() {
        var captor = org.mockito.ArgumentCaptor.forClass(InvoiceExtraction.class);
        verify(extractions, atLeastOnce()).save(captor.capture()); return captor.getAllValues();
    }
    private boolean hasType(Iterable<InvoiceDiscrepancy> rows, String type) {
        for (var row : rows) if (row.getType().equals(type)) return true; return false;
    }
    private BigDecimal money(String value) { return new BigDecimal(value); }
}
