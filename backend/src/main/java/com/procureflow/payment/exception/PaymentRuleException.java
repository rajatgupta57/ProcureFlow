package com.procureflow.payment.exception;

public class PaymentRuleException extends RuntimeException {
    public PaymentRuleException(String message) { super(message); }
    public PaymentRuleException(String message, Throwable cause) { super(message,cause); }
}
