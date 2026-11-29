package com.procureflow.invoice.dto;

import java.util.List;
public record InvoicePageResponse(List<InvoiceResponse> content, int page, int size,
        long totalElements, int totalPages, boolean last) { }
