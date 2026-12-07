package com.procureflow.invoice.processing;

import static org.junit.jupiter.api.Assertions.*;
import com.google.genai.errors.ClientException;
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

    @Test void classifiesClientExceptionCategoriesAccurately() {
        assertEquals("SAFETY_FILTER", GeminiInvoiceExtractor.classifyApiFailure(
                new ClientException(400, "FAILED_PRECONDITION", "Response blocked by safety filter")));
        assertEquals("INVALID_CREDENTIALS", GeminiInvoiceExtractor.classifyApiFailure(
                new ClientException(400, "INVALID_ARGUMENT", "API key not valid. Please pass a valid API_KEY_INVALID.")));
        assertEquals("INVALID_CREDENTIALS", GeminiInvoiceExtractor.classifyApiFailure(
                new ClientException(401, "UNAUTHENTICATED", "Missing credentials")));
        assertEquals("QUOTA_OR_RATE_LIMIT", GeminiInvoiceExtractor.classifyApiFailure(
                new ClientException(429, "RESOURCE_EXHAUSTED", "Quota exceeded for gemini-2.5-flash")));
        assertEquals("PERMISSION_OR_MODEL_ERROR", GeminiInvoiceExtractor.classifyApiFailure(
                new ClientException(404, "NOT_FOUND", "models/gemini-2.5-flash is not found")));
        assertEquals("PERMISSION_OR_MODEL_ERROR", GeminiInvoiceExtractor.classifyApiFailure(
                new ClientException(403, "PERMISSION_DENIED", "Generative Language API has not been used")));
        assertEquals("CLIENT_ERROR", GeminiInvoiceExtractor.classifyApiFailure(
                new ClientException(400, "INVALID_ARGUMENT", "Unsupported MIME type")));
    }

    @Test void sanitizesSecretsEmailsNewlinesAndTruncatesDiagnosticOutput() {
        String raw = "Failure\nwith x-goog-api-key=secret-val AIzaSyDummyKey1234567890 "
                + "Bearer tok_abc.def user@example.com "
                + "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig "
                + "X".repeat(250);
        var ex = new ClientException(429, "RESOURCE_EXHAUSTED", raw);

        String formatted = GeminiInvoiceExtractor.formatApiFailureDiagnostic(ex);

        assertTrue(formatted.contains("category=QUOTA_OR_RATE_LIMIT"));
        assertTrue(formatted.contains("httpStatus=429"));
        assertTrue(formatted.contains("apiStatus=RESOURCE_EXHAUSTED"));
        assertFalse(formatted.contains("AIzaSyDummyKey"));
        assertFalse(formatted.contains("secret-val"));
        assertFalse(formatted.contains("tok_abc.def"));
        assertFalse(formatted.contains("user@example.com"));
        assertFalse(formatted.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertFalse(formatted.contains("\n"));
        assertTrue(formatted.endsWith("..."));
        assertEquals("n/a", GeminiInvoiceExtractor.sanitizeDiagnosticText("   "));
    }
}
