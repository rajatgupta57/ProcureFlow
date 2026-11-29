package com.procureflow.purchaseorder.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseOrderRequest(
        @NotNull UUID purchaseRequestId,
        @NotNull UUID vendorId,
        @NotNull LocalDate orderDate,
        @NotEmpty List<@Valid PurchaseOrderItemRequest> items) { }
