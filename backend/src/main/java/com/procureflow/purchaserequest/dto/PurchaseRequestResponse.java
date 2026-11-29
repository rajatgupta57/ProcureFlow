package com.procureflow.purchaserequest.dto;

import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseRequestResponse(UUID id, String requestNumber, UUID requestedById,
        UUID assignedManagerId, UUID vendorId, String title, String description,
        BigDecimal estimatedAmount, LocalDate requiredDate, PurchaseRequestStatus status,
        List<PurchaseRequestItemResponse> items, Instant createdAt, Instant updatedAt) {
    public static PurchaseRequestResponse from(PurchaseRequest request) {
        return new PurchaseRequestResponse(request.getId(), request.getRequestNumber(), request.getRequestedById(),
                request.getAssignedManagerId(), request.getVendorId(), request.getTitle(), request.getDescription(),
                request.getEstimatedAmount(), request.getRequiredDate(), request.getStatus(),
                request.getItems().stream().map(PurchaseRequestItemResponse::from).toList(),
                request.getCreatedAt(), request.getUpdatedAt());
    }
}
