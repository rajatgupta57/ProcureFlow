package com.procureflow.purchaserequest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseRequestRequest(
        @NotBlank @Size(max = 150) String title,
        @NotBlank @Size(max = 4000) String description,
        @NotNull @FutureOrPresent LocalDate requiredDate,
        @NotNull UUID vendorId,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid PurchaseRequestItemRequest> items
) { }
