package com.procureflow.payment.dto;

import com.procureflow.payment.PaymentMethod;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PaymentRequest(@NotBlank @Size(max=150) String transactionReference,
        @NotNull @PastOrPresent LocalDate paymentDate,
        @NotNull @Positive BigDecimal amount, @NotNull PaymentMethod paymentMethod,
        @Size(max=4000) String notes) { }
