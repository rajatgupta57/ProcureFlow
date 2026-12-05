package com.procureflow.invoice.processing;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GeminiInvoiceExtractorTest {
    private final GeminiInvoiceExtractor extractor = new GeminiInvoiceExtractor("");

    @Test void parsesStructuredValuesAndKeepsMissingFieldsNull() throws Exception {
        var data = extractor.parse("""
                {"invoiceNumber":"INV-9","invoiceDate":"2026-01-02","totalAmount":123.45,
                 "lineItems":[{"description":"Paper","quantity":2,"unitPrice":50,"lineTotal":100}]}
                """);
        assertEquals("INV-9", data.invoiceNumber());
        assertNull(data.vendorName());
        assertNull(data.dueDate());
        assertEquals(1, data.lineItems().size());
    }

    @Test void rejectsMalformedAndNegativeFinancialValues() {
        assertThrows(Exception.class, () -> extractor.parse("not json"));
        assertThrows(IllegalArgumentException.class, () -> extractor.parse("{\"totalAmount\":-5}"));
        assertThrows(IllegalArgumentException.class, () -> extractor.parse("{\"subtotal\":-1}"));
        assertThrows(IllegalArgumentException.class, () -> extractor.parse("{\"taxAmount\":-1}"));
        assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class, () -> extractor.parse("{\"lineItems\":[null]}"));
        assertThrows(IllegalArgumentException.class, () -> extractor.parse(
                "{\"lineItems\":[{\"description\":\"Paper\",\"quantity\":1,\"unitPrice\":-10}]}"));
        assertThrows(IllegalStateException.class, () -> extractor.extract(new byte[] {1, 2, 3}));
    }
}
