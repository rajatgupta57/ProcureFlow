package com.procureflow.purchaserequest;

import com.procureflow.purchaserequest.dto.PurchaseRequestPageResponse;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchase-requests")
public class ProcurementPurchaseRequestController {
    private final PurchaseRequestService purchaseRequestService;

    public ProcurementPurchaseRequestController(PurchaseRequestService purchaseRequestService) {
        this.purchaseRequestService = purchaseRequestService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')")
    public PurchaseRequestPageResponse search(
            @RequestParam(required = false) PurchaseRequestStatus status,
            @RequestParam(required = false) UUID vendorId,
            @RequestParam(defaultValue = "false") boolean unconvertedOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return purchaseRequestService.search(status, vendorId, unconvertedOnly, page, size);
    }
}
