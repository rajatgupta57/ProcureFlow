package com.procureflow.invoice.processing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceExtractionData(String invoiceNumber, LocalDate invoiceDate, LocalDate dueDate,
        String vendorName, String vendorGstin, String poNumber, String currency, BigDecimal subtotal,
        BigDecimal taxAmount, BigDecimal totalAmount, List<LineItem> lineItems) {
    public InvoiceExtractionData { lineItems = lineItems == null ? List.of() : List.copyOf(lineItems); }
    public record LineItem(String description, BigDecimal quantity, BigDecimal unitPrice,
            BigDecimal taxRate, BigDecimal lineTotal) { }
}
