package com.procureflow.purchaseorder.dto;

import com.procureflow.purchaseorder.PurchaseOrderStatus;
import jakarta.validation.constraints.NotNull;

public record PurchaseOrderStatusRequest(@NotNull PurchaseOrderStatus status) { }
