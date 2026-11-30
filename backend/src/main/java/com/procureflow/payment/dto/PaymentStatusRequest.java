package com.procureflow.payment.dto;

import com.procureflow.payment.PaymentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentStatusRequest(@NotNull PaymentStatus status, @NotBlank @Size(max=4000) String reason) { }
