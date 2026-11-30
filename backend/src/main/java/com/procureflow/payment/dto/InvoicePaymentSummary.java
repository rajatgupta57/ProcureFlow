package com.procureflow.payment.dto;

import com.procureflow.invoice.InvoicePaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;

public record InvoicePaymentSummary(UUID invoiceId, BigDecimal invoiceAmount, BigDecimal paidAmount,
        BigDecimal outstandingBalance, String currency, InvoicePaymentStatus paymentStatus) { }
