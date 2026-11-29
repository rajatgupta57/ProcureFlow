package com.procureflow.purchaseorder.dto;

import com.procureflow.purchaseorder.PurchaseOrderItem;
import java.math.BigDecimal;
import java.util.UUID;

public record PurchaseOrderItemResponse(UUID id, String itemName, String description,
        BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal taxAmount,
        BigDecimal lineTotal) {
    public static PurchaseOrderItemResponse from(PurchaseOrderItem item) {
        return new PurchaseOrderItemResponse(item.getId(), item.getItemName(), item.getDescription(),
                item.getQuantity(), item.getUnitPrice(), item.getTaxRate(), item.getTaxAmount(),
                item.getLineTotal());
    }
}
