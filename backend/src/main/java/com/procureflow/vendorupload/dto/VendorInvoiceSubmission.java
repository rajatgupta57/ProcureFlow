package com.procureflow.vendorupload.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record VendorInvoiceSubmission(@NotBlank @Size(max = 100) String invoiceNumber,
        @NotNull LocalDate invoiceDate, LocalDate dueDate,
        @NotNull @DecimalMin("0.01") BigDecimal invoiceAmount,
        @DecimalMin("0.00") BigDecimal taxAmount) { }
