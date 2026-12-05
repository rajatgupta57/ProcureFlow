package com.procureflow.vendorupload;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.InvoiceService;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.invoice.dto.InvoiceResponse;
import com.procureflow.vendorupload.dto.VendorInvoiceSubmission;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class VendorUploadLinkServiceTest {
    @Mock VendorUploadLinkRepository links;
    @Mock PurchaseOrderRepository purchaseOrders;
    @Mock EmployeeRepository employees;
    @Mock InvoiceService invoices;
    @Mock InvoiceRepository invoiceRepository;
    @Mock AuditService audit;
    VendorUploadLinkService service;
    UUID finance = UUID.randomUUID(), poId = UUID.randomUUID();
    PurchaseOrder po;

    @BeforeEach void setup() {
        service = new VendorUploadLinkService(links, purchaseOrders, employees, invoices, invoiceRepository, audit);
        po = mock(PurchaseOrder.class);
    }

    @Test void generationStoresOnlyHashAndDefaultsToThirtyDays() {
        when(employees.existsByIdAndRoleAndActiveTrue(finance, EmployeeRole.FINANCE)).thenReturn(true);
        when(purchaseOrders.findByIdForUpdate(poId)).thenReturn(Optional.of(po));
        when(po.getStatus()).thenReturn(PurchaseOrderStatus.SENT);
        VendorUploadLink old = new VendorUploadLink(UUID.randomUUID(), poId, "c".repeat(64), finance,
                Instant.now().minusSeconds(100), Instant.now().plusSeconds(500));
        when(links.findFirstByPurchaseOrderIdAndStatusOrderByCreatedAtDesc(poId, "ACTIVE")).thenReturn(Optional.of(old));
        when(links.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.generate(finance, poId, true);
        String token = result.uploadUrl().substring(result.uploadUrl().lastIndexOf('/') + 1);
        assertEquals(43, token.length());
        ArgumentCaptor<VendorUploadLink> saved = ArgumentCaptor.forClass(VendorUploadLink.class);
        verify(links).saveAndFlush(saved.capture());
        assertNotEquals(token, saved.getValue().getTokenHash());
        assertEquals(64, saved.getValue().getTokenHash().length());
        assertTrue(saved.getValue().getExpiresAt().isAfter(Instant.now().plusSeconds(29L * 86400)));
        assertTrue(saved.getValue().getExpiresAt().isBefore(Instant.now().plusSeconds(31L * 86400)));
        assertEquals("REVOKED", old.getStatus());
        verify(audit).record(eq(finance), eq(com.procureflow.audit.AuditAction.VENDOR_UPLOAD_LINK_REVOKED),
                eq("VENDOR_UPLOAD_LINK"), eq(old.getId()), anyMap());
        verify(audit).record(eq(finance), eq(com.procureflow.audit.AuditAction.VENDOR_UPLOAD_LINK_REGENERATED),
                eq("VENDOR_UPLOAD_LINK"), any(), anyMap());
    }

    @Test void expiredRevokedAndClosedPoLinksAreRejectedWithGenericError() {
        String hash = hashToken("A".repeat(43));
        VendorUploadLink expired = new VendorUploadLink(UUID.randomUUID(), poId, hash, finance,
                Instant.now().minusSeconds(40L * 86400), Instant.now().minusSeconds(1));
        VendorUploadLink active = new VendorUploadLink(UUID.randomUUID(), poId, hash, finance,
                Instant.now(), Instant.now().plusSeconds(500));
        when(links.findByTokenHash(anyString())).thenReturn(Optional.of(expired), Optional.of(expired), Optional.of(active));
        when(purchaseOrders.findById(poId)).thenReturn(Optional.of(po));
        when(po.getStatus()).thenReturn(PurchaseOrderStatus.COMPLETED);
        assertThrows(RuntimeException.class, () -> service.validate("A".repeat(43)));
        expired.revoke(Instant.now());
        assertThrows(RuntimeException.class, () -> service.validate("A".repeat(43)));

        assertThrows(RuntimeException.class, () -> service.validate("A".repeat(43)));
    }

    @Test void activeLinkCanBeReusedAndUploadKeepsLinkedPoAssociation() {
        String token = "B".repeat(43);
        VendorUploadLink active = new VendorUploadLink(UUID.randomUUID(), poId, hashToken(token), finance,
                Instant.now(), Instant.now().plusSeconds(500));
        when(links.findByTokenHash(anyString())).thenReturn(Optional.of(active));
        when(purchaseOrders.findById(poId)).thenReturn(Optional.of(po));
        when(purchaseOrders.findByIdForUpdate(poId)).thenReturn(Optional.of(po));
        when(po.getStatus()).thenReturn(PurchaseOrderStatus.SENT);
        when(po.getId()).thenReturn(poId);
        when(po.getPoNumber()).thenReturn("PO-2026-000123");
        when(po.getVendorName()).thenReturn("Acme Supplies");
        when(po.getTotalAmount()).thenReturn(new java.math.BigDecimal("1500.00"));
        Invoice prior = mock(Invoice.class);
        when(prior.getInvoiceNumber()).thenReturn("INV-PRIOR-1");
        when(prior.getInvoiceDate()).thenReturn(java.time.LocalDate.of(2026, 12, 1));
        when(prior.getInvoiceAmount()).thenReturn(new java.math.BigDecimal("500.00"));
        when(prior.getStatus()).thenReturn(InvoiceStatus.VERIFIED);
        when(invoiceRepository.findAllByPurchaseOrder_IdOrderByCreatedAtDesc(poId)).thenReturn(java.util.List.of(prior));
        var valid = service.validate(token);
        assertEquals("ACTIVE", valid.status());
        assertEquals("PO-2026-000123", valid.poNumber());
        assertEquals("Acme Supplies", valid.vendorName());
        assertEquals(new java.math.BigDecimal("1500.00"), valid.poTotalAmount());
        assertEquals(1, valid.priorInvoices().size());
        assertEquals("INV-PRIOR-1", valid.priorInvoices().getFirst().invoiceNumber());
        assertEquals(InvoiceStatus.VERIFIED, valid.priorInvoices().getFirst().status());

        UUID invoiceId = UUID.randomUUID();
        when(invoices.registerFromVendorLink(any(), eq(poId), any(), any())).thenReturn(
                new InvoiceResponse(invoiceId, "INV-1", poId, UUID.randomUUID(), "Vendor", java.time.LocalDate.now(),
                        null, java.math.BigDecimal.TEN, null, "INR", "invoice.pdf", 10,
                        InvoiceStatus.RECEIVED, Instant.now(), Instant.now()));
        var submission = new VendorInvoiceSubmission("INV-1", java.time.LocalDate.now(), null,
                java.math.BigDecimal.TEN, null);
        var pdf = new MockMultipartFile("file", "invoice.pdf", "application/pdf", "%PDF-test".getBytes());
        assertEquals(invoiceId, service.upload(token, submission, pdf).id());
        assertEquals(invoiceId, service.upload(token, submission, pdf).id());
        var requestCaptor = org.mockito.ArgumentCaptor.forClass(com.procureflow.invoice.dto.InvoiceRequest.class);
        verify(invoices, times(2)).registerFromVendorLink(any(), eq(poId), requestCaptor.capture(), eq(pdf));
        assertEquals(poId, requestCaptor.getAllValues().get(0).purchaseOrderId());
        assertEquals(poId, requestCaptor.getAllValues().get(1).purchaseOrderId());
        verify(audit, times(2)).record(any(), eq(com.procureflow.audit.AuditAction.VENDOR_INVOICE_UPLOADED),
                eq("INVOICE"), eq(invoiceId), anyMap());
    }

    @Test void statusAllowsFinanceAuditorAndAdmin() {
        UUID auditorId = UUID.randomUUID();
        when(employees.existsByIdAndRoleInAndActiveTrue(
                eq(auditorId),
                argThat(roles -> roles.containsAll(java.util.List.of(
                        EmployeeRole.FINANCE, EmployeeRole.AUDITOR, EmployeeRole.ADMIN)))))
                .thenReturn(true);
        when(purchaseOrders.existsById(poId)).thenReturn(true);
        VendorUploadLink active = new VendorUploadLink(UUID.randomUUID(), poId, "d".repeat(64), finance,
                Instant.now(), Instant.now().plusSeconds(500));
        when(links.findFirstByPurchaseOrderIdAndStatusOrderByCreatedAtDesc(poId, "ACTIVE"))
                .thenReturn(Optional.of(active));

        var result = service.status(auditorId, poId);
        assertEquals("ACTIVE", result.status());
        assertEquals(poId, result.purchaseOrderId());
    }

    private String hashToken(String token) {
        try { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(java.nio.charset.StandardCharsets.US_ASCII))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
