package com.procureflow.purchaserequest;

import com.procureflow.purchaserequest.dto.PurchaseRequestPageResponse;
import com.procureflow.purchaserequest.dto.PurchaseRequestRequest;
import com.procureflow.purchaserequest.dto.PurchaseRequestResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/employees/{employeeId}/purchase-requests")
public class PurchaseRequestController {
    private final PurchaseRequestService purchaseRequestService;

    public PurchaseRequestController(PurchaseRequestService purchaseRequestService) {
        this.purchaseRequestService = purchaseRequestService;
    }

    @PostMapping
    public ResponseEntity<PurchaseRequestResponse> create(@PathVariable UUID employeeId,
            @Valid @RequestBody PurchaseRequestRequest request) {
        PurchaseRequestResponse response = purchaseRequestService.create(employeeId, request);
        return ResponseEntity.created(URI.create("/api/v1/employees/" + employeeId
                + "/purchase-requests/" + response.id())).body(response);
    }

    @GetMapping
    public PurchaseRequestPageResponse list(@PathVariable UUID employeeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return purchaseRequestService.list(employeeId, page, size);
    }

    @GetMapping("/{requestId}")
    public PurchaseRequestResponse getById(@PathVariable UUID employeeId, @PathVariable UUID requestId) {
        return purchaseRequestService.getById(employeeId, requestId);
    }

    @PutMapping("/{requestId}")
    public PurchaseRequestResponse update(@PathVariable UUID employeeId, @PathVariable UUID requestId,
            @Valid @RequestBody PurchaseRequestRequest request) {
        return purchaseRequestService.update(employeeId, requestId, request);
    }

    @PatchMapping("/{requestId}/cancel")
    public PurchaseRequestResponse cancel(@PathVariable UUID employeeId, @PathVariable UUID requestId) {
        return purchaseRequestService.cancel(employeeId, requestId);
    }
}
