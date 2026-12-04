package com.procureflow.vendor.dto;

import java.util.List;

public record VendorPageResponse(
        List<VendorResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) { }
