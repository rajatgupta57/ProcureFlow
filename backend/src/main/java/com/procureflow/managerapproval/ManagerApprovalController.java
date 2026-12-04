package com.procureflow.managerapproval;

import com.procureflow.managerapproval.dto.ApprovalDecisionPageResponse;
import com.procureflow.managerapproval.dto.ApprovalDecisionRequest;
import com.procureflow.managerapproval.dto.ApprovalDecisionResponse;
import com.procureflow.managerapproval.dto.ApprovalRemarksRequest;
import com.procureflow.purchaserequest.dto.PurchaseRequestPageResponse;
import com.procureflow.purchaserequest.dto.PurchaseRequestResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.procureflow.auth.AuthPrincipal;

@RestController
@RequestMapping("/api/v1/managers/{managerId}")
public class ManagerApprovalController {
    private final ManagerApprovalService service;

    public ManagerApprovalController(ManagerApprovalService service) { this.service = service; }

    @GetMapping("/approvals")
    @PreAuthorize("hasRole('MANAGER')")
    public PurchaseRequestPageResponse pending(@PathVariable UUID managerId, @AuthenticationPrincipal AuthPrincipal actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listPending(actor.id(), page, size);
    }

    @GetMapping("/approvals/{requestId}")
    @PreAuthorize("hasRole('MANAGER')")
    public PurchaseRequestResponse getPending(@PathVariable UUID managerId, @AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID requestId) {
        return service.getPending(actor.id(), requestId);
    }

    @PostMapping("/approvals/{requestId}/approve")
    @PreAuthorize("hasRole('MANAGER')")
    public ApprovalDecisionResponse approve(
            @PathVariable UUID managerId,
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID requestId,
            @Valid @RequestBody(required = false) ApprovalRemarksRequest request) {
        return service.approve(actor.id(), requestId, request == null ? null : request.reason());
    }

    @PostMapping("/approvals/{requestId}/reject")
    @PreAuthorize("hasRole('MANAGER')")
    public ApprovalDecisionResponse reject(@PathVariable UUID managerId, @AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID requestId,
            @Valid @RequestBody ApprovalDecisionRequest request) {
        return service.reject(actor.id(), requestId, request.reason());
    }

    @GetMapping("/approval-history")
    @PreAuthorize("hasRole('MANAGER')")
    public ApprovalDecisionPageResponse history(@PathVariable UUID managerId, @AuthenticationPrincipal AuthPrincipal actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.history(actor.id(), page, size);
    }
}
