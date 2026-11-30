package com.procureflow.vendorupload.dto;

import java.time.Instant;
import java.util.UUID;

public record VendorUploadLinkStatus(UUID purchaseOrderId, String status, Instant expiresAt) { }
