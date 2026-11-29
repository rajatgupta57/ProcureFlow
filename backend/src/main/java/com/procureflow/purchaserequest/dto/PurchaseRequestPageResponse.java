package com.procureflow.purchaserequest.dto;

import java.util.List;

public record PurchaseRequestPageResponse(List<PurchaseRequestResponse> content, int page, int size,
        long totalElements, int totalPages, boolean last) { }
