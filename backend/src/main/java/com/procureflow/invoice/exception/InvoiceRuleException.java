package com.procureflow.invoice.exception;
public class InvoiceRuleException extends RuntimeException {
    public InvoiceRuleException(String message) { super(message); }
    public InvoiceRuleException(String message, Throwable cause) { super(message, cause); }
}
