package com.procureflow.purchaseorder.dto;

import java.util.List;

public record PurchaseOrderPageResponse(List<PurchaseOrderResponse> content, int page, int size,
        long totalElements, int totalPages, boolean last) { }
