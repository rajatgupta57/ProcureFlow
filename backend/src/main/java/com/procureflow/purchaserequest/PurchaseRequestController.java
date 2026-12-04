package com.procureflow.purchaserequest;

import com.procureflow.audit.dto.AuditEventPageResponse;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.procureflow.auth.AuthPrincipal;

@RestController
@RequestMapping("/api/v1/employees/{employeeId}/purchase-requests")
public class PurchaseRequestController {
    private final PurchaseRequestService purchaseRequestService;

    public PurchaseRequestController(PurchaseRequestService purchaseRequestService) {
        this.purchaseRequestService = purchaseRequestService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public ResponseEntity<PurchaseRequestResponse> create(@PathVariable UUID employeeId, @AuthenticationPrincipal AuthPrincipal actor,
            @Valid @RequestBody PurchaseRequestRequest request) {
        PurchaseRequestResponse response = purchaseRequestService.create(actor.id(), request);
        return ResponseEntity.created(URI.create("/api/v1/employees/" + actor.id()
                + "/purchase-requests/" + response.id())).body(response);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public PurchaseRequestPageResponse list(@PathVariable UUID employeeId, @AuthenticationPrincipal AuthPrincipal actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return purchaseRequestService.list(actor.id(), page, size);
    }

    @GetMapping("/{requestId}")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public PurchaseRequestResponse getById(@PathVariable UUID employeeId, @AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID requestId) {
        return purchaseRequestService.getById(actor.id(), requestId);
    }

    @GetMapping("/{requestId}/activity")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public AuditEventPageResponse getActivity(
            @PathVariable UUID employeeId,
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID requestId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return purchaseRequestService.getActivity(actor.id(), requestId, page, size);
    }

    @PutMapping("/{requestId}")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public PurchaseRequestResponse update(@PathVariable UUID employeeId, @AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID requestId,
            @Valid @RequestBody PurchaseRequestRequest request) {
        return purchaseRequestService.update(actor.id(), requestId, request);
    }

    @PatchMapping("/{requestId}/cancel")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public PurchaseRequestResponse cancel(@PathVariable UUID employeeId, @AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID requestId) {
        return purchaseRequestService.cancel(actor.id(), requestId);
    }
}
