package com.procureflow.managerapproval;

import com.procureflow.managerapproval.dto.ApprovalDecisionPageResponse;
import com.procureflow.managerapproval.dto.ApprovalDecisionRequest;
import com.procureflow.managerapproval.dto.ApprovalDecisionResponse;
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

@RestController
@RequestMapping("/api/v1/managers/{managerId}")
public class ManagerApprovalController {
    private final ManagerApprovalService service;

    public ManagerApprovalController(ManagerApprovalService service) { this.service = service; }

    @GetMapping("/approvals")
    public PurchaseRequestPageResponse pending(@PathVariable UUID managerId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listPending(managerId, page, size);
    }

    @GetMapping("/approvals/{requestId}")
    public PurchaseRequestResponse getPending(@PathVariable UUID managerId, @PathVariable UUID requestId) {
        return service.getPending(managerId, requestId);
    }

    @PostMapping("/approvals/{requestId}/approve")
    public ApprovalDecisionResponse approve(@PathVariable UUID managerId, @PathVariable UUID requestId) {
        return service.approve(managerId, requestId);
    }

    @PostMapping("/approvals/{requestId}/reject")
    public ApprovalDecisionResponse reject(@PathVariable UUID managerId, @PathVariable UUID requestId,
            @Valid @RequestBody ApprovalDecisionRequest request) {
        return service.reject(managerId, requestId, request.reason());
    }

    @GetMapping("/approval-history")
    public ApprovalDecisionPageResponse history(@PathVariable UUID managerId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.history(managerId, page, size);
    }
}
