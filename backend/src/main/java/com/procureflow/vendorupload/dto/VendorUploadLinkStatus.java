package com.procureflow.vendorupload.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record VendorUploadLinkStatus(
        UUID purchaseOrderId,
        String status,
        Instant expiresAt,
        String poNumber,
        String vendorName,
        BigDecimal poTotalAmount,
        List<VendorSubmittedInvoiceSummary> priorInvoices) {

    public VendorUploadLinkStatus(UUID purchaseOrderId, String status, Instant expiresAt) {
        this(purchaseOrderId, status, expiresAt, null, null, null, List.of());
    }
}
