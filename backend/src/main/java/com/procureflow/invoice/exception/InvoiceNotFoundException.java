package com.procureflow.invoice.exception;
import java.util.UUID;
public class InvoiceNotFoundException extends RuntimeException {
    public InvoiceNotFoundException(UUID id) { super("Invoice not found: " + id); }
}
