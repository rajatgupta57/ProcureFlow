package com.procureflow.purchaserequest.dto;

import com.procureflow.purchaserequest.PurchaseRequestItem;
import java.math.BigDecimal;
import java.util.UUID;

public record PurchaseRequestItemResponse(UUID id, String itemName, String description,
        BigDecimal quantity, BigDecimal estimatedUnitPrice, BigDecimal estimatedLineTotal) {
    public static PurchaseRequestItemResponse from(PurchaseRequestItem item) {
        return new PurchaseRequestItemResponse(item.getId(), item.getItemName(), item.getDescription(),
                item.getQuantity(), item.getEstimatedUnitPrice(), item.getEstimatedLineTotal());
    }
}
