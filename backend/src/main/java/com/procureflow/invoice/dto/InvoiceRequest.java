package com.procureflow.invoice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record InvoiceRequest(@NotBlank @Size(max = 100) String invoiceNumber,
        @NotNull UUID purchaseOrderId, @NotNull LocalDate invoiceDate, LocalDate dueDate,
        @NotNull @DecimalMin(value = "0.01") BigDecimal invoiceAmount,
        @DecimalMin(value = "0.00") BigDecimal taxAmount) { }
