package com.procureflow.invoice;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.procureflow.employee.EmployeeRepository;
import com.procureflow.audit.AuditService;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.invoice.exception.InvoiceFileNotFoundException;
import com.procureflow.invoice.processing.ExtractionStatus;
import com.procureflow.invoice.processing.InvoiceDiscrepancyRepository;
import com.procureflow.invoice.processing.InvoiceExtraction;
import com.procureflow.invoice.processing.InvoiceExtractionRepository;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.vendor.Vendor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {
    @Mock InvoiceRepository invoices;
    @Mock PurchaseOrderRepository purchaseOrders;
    @Mock EmployeeRepository employees;
    @Mock FileStorageService storage;
    @Mock AuditService audit;
    InvoiceService service;
    UUID financeId = UUID.randomUUID(), poId = UUID.randomUUID(), vendorId = UUID.randomUUID();
    Vendor vendor;
    PurchaseOrder po;

    @BeforeEach void setup() {
        service = new InvoiceService(invoices, purchaseOrders, employees, storage, audit);
        vendor = new Vendor(vendorId, "Vendor", null, "v@example.test", null, null, null, null, null, null);
        po = mock(PurchaseOrder.class);
    }

    @Test void registersPartialInvoiceAndAllowsAnotherInvoiceForSamePo() throws Exception {
        stubEligiblePo();
        when(employees.existsByIdAndRoleAndActiveTrue(eq(financeId), any())).thenReturn(true);
        when(invoices.existsByVendor_IdAndInvoiceNumber(any(), any())).thenReturn(false);
        when(storage.store(any())).thenReturn(new FileStorageService.StoredFile(UUID.randomUUID()+".pdf", "scan.pdf", 8));
        when(invoices.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        MockMultipartFile pdf = new MockMultipartFile("file", "scan.pdf", "application/pdf", "%PDF-test".getBytes());
        var first = service.register(financeId, request("INV-1"), pdf);
        var second = service.register(financeId, request("INV-2"), pdf);
        assertEquals(poId, first.purchaseOrderId());
        assertEquals(vendorId, second.vendorId());
        assertEquals(new BigDecimal("12.50"), first.invoiceAmount());
        verify(invoices, times(2)).saveAndFlush(any());
        verify(audit, times(2)).record(eq(financeId), eq(com.procureflow.audit.AuditAction.INVOICE_REGISTERED),
                eq("INVOICE"), any(), anyMap());
    }

    @Test void rejectsDuplicateInvoiceNumber() {
        when(po.getStatus()).thenReturn(PurchaseOrderStatus.SENT);
        when(po.getVendor()).thenReturn(vendor);
        when(employees.existsByIdAndRoleAndActiveTrue(eq(financeId), any())).thenReturn(true);
        when(purchaseOrders.findByIdForUpdate(poId)).thenReturn(Optional.of(po));
        when(invoices.existsByVendor_IdAndInvoiceNumber(vendorId, "INV-1")).thenReturn(true);
        assertThrows(InvoiceRuleException.class, () -> service.register(financeId, request("INV-1"), validPdf()));
        verifyNoInteractions(storage);
    }

    @Test void rejectsBadPdfAndClosedPurchaseOrder() {
        when(employees.existsByIdAndRoleAndActiveTrue(eq(financeId), any())).thenReturn(true);
        assertThrows(InvoiceRuleException.class, () -> service.register(financeId, request("X"),
                new MockMultipartFile("file", "x.pdf", "application/pdf", "not pdf".getBytes())));
        when(po.getStatus()).thenReturn(PurchaseOrderStatus.COMPLETED);
        when(purchaseOrders.findByIdForUpdate(poId)).thenReturn(Optional.of(po));
        assertThrows(InvoiceRuleException.class, () -> service.register(financeId, request("X"), validPdf()));
    }

    @Test void verificationRequiresMatchedOrResolvedExtractionAndNoOpenDiscrepancies() {
        InvoiceExtractionRepository extractionRepo = mock(InvoiceExtractionRepository.class);
        InvoiceDiscrepancyRepository discrepancyRepo = mock(InvoiceDiscrepancyRepository.class);
        InvoiceService guardedService = new InvoiceService(
                invoices, purchaseOrders, employees, storage, audit, extractionRepo, discrepancyRepo);

        UUID invoiceId = UUID.randomUUID();
        when(po.getId()).thenReturn(poId);
        Invoice inv = new Invoice(invoiceId, "INV-GUARD", po, vendor, LocalDate.now(), null,
                BigDecimal.TEN, null, UUID.randomUUID() + ".pdf", "inv.pdf", 10);
        inv.transitionTo(InvoiceStatus.UNDER_REVIEW);

        when(employees.existsByIdAndRoleAndActiveTrue(financeId, com.procureflow.employee.EmployeeRole.FINANCE))
                .thenReturn(true);
        when(invoices.findById(invoiceId)).thenReturn(Optional.of(inv));

        // Missing extraction -> rejected
        when(extractionRepo.findByInvoiceId(invoiceId)).thenReturn(Optional.empty());
        assertThrows(InvoiceRuleException.class,
                () -> guardedService.updateStatus(financeId, invoiceId, InvoiceStatus.VERIFIED));

        // Discrepancy still open -> rejected
        InvoiceExtraction discFound = new InvoiceExtraction(invoiceId);
        discFound.start();
        discFound.complete("{}", BigDecimal.TEN, true);
        when(extractionRepo.findByInvoiceId(invoiceId)).thenReturn(Optional.of(discFound));
        assertThrows(InvoiceRuleException.class,
                () -> guardedService.updateStatus(financeId, invoiceId, InvoiceStatus.VERIFIED));

        // Marked RESOLVED, but an OPEN discrepancy row still exists -> rejected
        discFound.markResolved();
        when(discrepancyRepo.existsByInvoiceIdAndStatus(invoiceId, "OPEN")).thenReturn(true);
        assertThrows(InvoiceRuleException.class,
                () -> guardedService.updateStatus(financeId, invoiceId, InvoiceStatus.VERIFIED));

        // Zero OPEN discrepancies -> succeeds
        when(discrepancyRepo.existsByInvoiceIdAndStatus(invoiceId, "OPEN")).thenReturn(false);
        when(invoices.saveAndFlush(inv)).thenReturn(inv);
        var verified = guardedService.updateStatus(financeId, invoiceId, InvoiceStatus.VERIFIED);
        assertEquals(InvoiceStatus.VERIFIED, verified.status());
    }

    @Test void enforcesInvoiceStatusTransitions() {
        Invoice invoice = new Invoice(UUID.randomUUID(), "INV", null, null, LocalDate.now(), null,
                BigDecimal.ONE, null, UUID.randomUUID() + ".pdf", "invoice.pdf", 8);
        invoice.transitionTo(InvoiceStatus.UNDER_REVIEW);
        invoice.transitionTo(InvoiceStatus.VERIFIED);
        assertThrows(IllegalStateException.class, () -> invoice.transitionTo(InvoiceStatus.REJECTED));
    }

    @Test void rejectsOversizedFileAndReportsMissingStoredFile() throws Exception {
        when(employees.existsByIdAndRoleAndActiveTrue(eq(financeId), any())).thenReturn(true);
        var tooLarge = new MockMultipartFile("file", "big.pdf", "application/pdf",
                new byte[(int) InvoiceService.MAX_FILE_SIZE + 1]);
        assertThrows(InvoiceRuleException.class, () -> service.register(financeId, request("BIG"), tooLarge));
        UUID invoiceId = UUID.randomUUID();
        Invoice invoice = mock(Invoice.class);
        when(invoices.findById(invoiceId)).thenReturn(Optional.of(invoice));
        when(invoice.getFileReference()).thenReturn(UUID.randomUUID() + ".pdf");
        when(storage.load(any())).thenThrow(new java.io.IOException("missing"));
        assertThrows(InvoiceFileNotFoundException.class, () -> service.download(invoiceId));
    }

    private InvoiceRequest request(String number) { return new InvoiceRequest(number, poId, LocalDate.now(), null, new BigDecimal("12.50"), null); }
    private void stubEligiblePo() {
        when(po.getStatus()).thenReturn(PurchaseOrderStatus.SENT);
        when(po.getVendor()).thenReturn(vendor);
        when(po.getId()).thenReturn(poId);
        when(purchaseOrders.findByIdForUpdate(poId)).thenReturn(Optional.of(po));
    }
    private MockMultipartFile validPdf() { return new MockMultipartFile("file", "x.pdf", "application/pdf", "%PDF-1.7".getBytes()); }
}
