package com.procureflow.invoice.exception;
import java.util.UUID;
public class InvoiceFileNotFoundException extends RuntimeException {
    public InvoiceFileNotFoundException(UUID id, Throwable cause) { super("Stored PDF for invoice " + id + " is unavailable", cause); }
}
