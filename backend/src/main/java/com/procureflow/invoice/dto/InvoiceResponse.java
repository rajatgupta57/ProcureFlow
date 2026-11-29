package com.procureflow.invoice.dto;

import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoiceStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InvoiceResponse(UUID id, String invoiceNumber, UUID purchaseOrderId, UUID vendorId,
        String vendorName, LocalDate invoiceDate, LocalDate dueDate, BigDecimal invoiceAmount,
        BigDecimal taxAmount, String currency, String fileName, long fileSizeBytes,
        InvoiceStatus status, Instant createdAt, Instant updatedAt) {
    public static InvoiceResponse from(Invoice invoice) {
        return new InvoiceResponse(invoice.getId(), invoice.getInvoiceNumber(), invoice.getPurchaseOrderId(),
                invoice.getVendorId(), invoice.getVendorName(), invoice.getInvoiceDate(), invoice.getDueDate(),
                invoice.getInvoiceAmount(), invoice.getTaxAmount(), invoice.getCurrency(),
                invoice.getOriginalFileName(), invoice.getFileSizeBytes(), invoice.getStatus(),
                invoice.getCreatedAt(), invoice.getUpdatedAt());
    }
}
