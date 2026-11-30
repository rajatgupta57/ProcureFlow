package com.procureflow.vendorupload.dto;

import java.time.Instant;
import java.util.UUID;

public record VendorUploadLinkResponse(UUID purchaseOrderId, String status, Instant expiresAt, String uploadUrl) { }
