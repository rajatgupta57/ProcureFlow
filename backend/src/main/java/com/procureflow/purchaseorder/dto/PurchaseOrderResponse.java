package com.procureflow.purchaseorder.dto;

import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseOrderResponse(UUID id, String poNumber, UUID purchaseRequestId,
        String requestNumber, UUID vendorId, String vendorName, UUID createdById, LocalDate orderDate,
        BigDecimal subtotal, BigDecimal taxAmount, BigDecimal totalAmount, PurchaseOrderStatus status,
        List<PurchaseOrderItemResponse> items, Instant createdAt, Instant updatedAt,
        UUID replacesPurchaseOrderId, String replacesPoNumber,
        UUID replacedByPurchaseOrderId, String replacedByPoNumber) {

    public static PurchaseOrderResponse from(PurchaseOrder order) {
        return from(order, null);
    }

    public static PurchaseOrderResponse from(PurchaseOrder order, PurchaseOrder replacedBy) {
        return new PurchaseOrderResponse(order.getId(), order.getPoNumber(), order.getPurchaseRequestId(),
                order.getRequestNumber(), order.getVendorId(), order.getVendorName(), order.getCreatedById(),
                order.getOrderDate(), order.getSubtotal(), order.getTaxAmount(), order.getTotalAmount(),
                order.getStatus(), order.getItems().stream().map(PurchaseOrderItemResponse::from).toList(),
                order.getCreatedAt(), order.getUpdatedAt(),
                order.getReplacesPurchaseOrderId(), order.getReplacesPoNumber(),
                replacedBy == null ? null : replacedBy.getId(),
                replacedBy == null ? null : replacedBy.getPoNumber());
    }
}
