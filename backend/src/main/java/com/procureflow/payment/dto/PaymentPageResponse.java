package com.procureflow.payment.dto;

import java.util.List;

public record PaymentPageResponse(List<PaymentResponse> payments, int page, int size,
        long totalElements, int totalPages, boolean last) { }
