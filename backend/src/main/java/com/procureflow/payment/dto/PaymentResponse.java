package com.procureflow.payment.dto;

import com.procureflow.payment.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PaymentResponse(UUID id, UUID invoiceId, UUID vendorId, String transactionReference,
        LocalDate paymentDate, BigDecimal amount, String currency, PaymentMethod paymentMethod,
        PaymentStatus status, String notes, UUID recordedBy, UUID statusChangedBy,
        String statusReason, Instant statusChangedAt, Instant createdAt, Instant updatedAt) {
    public static PaymentResponse from(Payment p) { return new PaymentResponse(p.getId(),p.getInvoiceId(),p.getVendorId(),p.getTransactionReference(),p.getPaymentDate(),p.getAmount(),"INR",p.getPaymentMethod(),p.getStatus(),p.getNotes(),p.getRecordedById(),p.getStatusChangedById(),p.getStatusReason(),p.getStatusChangedAt(),p.getCreatedAt(),p.getUpdatedAt()); }
}
