package com.procureflow.vendorupload.dto;

import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoiceStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

public record VendorSubmittedInvoiceSummary(
        String invoiceNumber,
        LocalDate invoiceDate,
        BigDecimal invoiceAmount,
        InvoiceStatus status) {
    public static VendorSubmittedInvoiceSummary from(Invoice invoice) {
        return new VendorSubmittedInvoiceSummary(
                invoice.getInvoiceNumber(),
                invoice.getInvoiceDate(),
                invoice.getInvoiceAmount(),
                invoice.getStatus());
    }
}
