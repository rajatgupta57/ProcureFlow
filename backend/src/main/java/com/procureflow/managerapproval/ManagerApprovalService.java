package com.procureflow.managerapproval;

import com.procureflow.employee.Employee;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.managerapproval.dto.ApprovalDecisionPageResponse;
import com.procureflow.managerapproval.dto.ApprovalDecisionResponse;
import com.procureflow.managerapproval.exception.ApprovalAccessException;
import com.procureflow.managerapproval.exception.ApprovalRequestNotFoundException;
import com.procureflow.managerapproval.exception.ApprovalStateException;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.purchaserequest.dto.PurchaseRequestPageResponse;
import com.procureflow.purchaserequest.dto.PurchaseRequestResponse;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ManagerApprovalService {
    private static final int MAX_PAGE_SIZE = 100;
    private final PurchaseRequestRepository requestRepository;
    private final ApprovalDecisionRepository decisionRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditService audit;

    public ManagerApprovalService(PurchaseRequestRepository requestRepository,
            ApprovalDecisionRepository decisionRepository, EmployeeRepository employeeRepository, AuditService audit) {
        this.requestRepository = requestRepository;
        this.decisionRepository = decisionRepository;
        this.employeeRepository = employeeRepository;
        this.audit = audit;
    }

    public PurchaseRequestPageResponse listPending(UUID managerId, int page, int size) {
        requireManager(managerId);
        validatePage(page, size);
        Page<PurchaseRequest> result = requestRepository.findAllByAssignedManager_IdAndStatus(managerId,
                PurchaseRequestStatus.PENDING_APPROVAL, PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PurchaseRequestPageResponse(result.getContent().stream()
                .map(PurchaseRequestResponse::from).toList(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    public PurchaseRequestResponse getPending(UUID managerId, UUID requestId) {
        requireManager(managerId);
        PurchaseRequest request = requestRepository.findByIdAndAssignedManager_Id(requestId, managerId)
                .orElseThrow(() -> new ApprovalRequestNotFoundException(requestId));
        if (request.getStatus() != PurchaseRequestStatus.PENDING_APPROVAL) {
            throw new ApprovalStateException("Only pending requests are available for approval");
        }
        return PurchaseRequestResponse.from(request);
    }

    @Transactional
    public ApprovalDecisionResponse approve(UUID managerId, UUID requestId) {
        return approve(managerId, requestId, null);
    }

    @Transactional
    public ApprovalDecisionResponse approve(UUID managerId, UUID requestId, String remarks) {
        String normalized = remarks == null || remarks.isBlank() ? null : remarks.trim();
        return decide(managerId, requestId, ApprovalDecisionType.APPROVED, normalized);
    }

    @Transactional
    public ApprovalDecisionResponse reject(UUID managerId, UUID requestId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApprovalStateException("A rejection reason is required");
        }
        return decide(managerId, requestId, ApprovalDecisionType.REJECTED, reason.trim());
    }

    public ApprovalDecisionPageResponse history(UUID managerId, int page, int size) {
        requireManager(managerId);
        validatePage(page, size);
        Page<ApprovalDecision> result = decisionRepository.findAllByManager_Id(managerId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "decidedAt")));
        return new ApprovalDecisionPageResponse(result.getContent().stream()
                .map(ApprovalDecisionResponse::from).toList(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    private ApprovalDecisionResponse decide(UUID managerId, UUID requestId,
            ApprovalDecisionType decisionType, String reason) {
        Employee manager = requireManager(managerId);
        PurchaseRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApprovalRequestNotFoundException(requestId));
        if (!request.getAssignedManagerId().equals(managerId)) {
            throw new ApprovalAccessException("Only the request's assigned manager can decide it");
        }
        if (request.getRequestedById().equals(managerId)) {
            throw new ApprovalAccessException("Employees cannot approve their own requests");
        }
        if (request.getStatus() != PurchaseRequestStatus.PENDING_APPROVAL) {
            throw new ApprovalStateException("Only pending requests can be approved or rejected");
        }
        PurchaseRequestStatus previous = request.getStatus();
        if (decisionType == ApprovalDecisionType.APPROVED) request.approve(); else request.reject();
        ApprovalDecision decision = new ApprovalDecision(UUID.randomUUID(), request, manager, decisionType, reason);
        requestRepository.saveAndFlush(request);
        ApprovalDecision saved = decisionRepository.saveAndFlush(decision);
        audit.record(managerId, decisionType == ApprovalDecisionType.APPROVED ? AuditAction.PURCHASE_REQUEST_APPROVED : AuditAction.PURCHASE_REQUEST_REJECTED,
                "PURCHASE_REQUEST", requestId, java.util.Map.of("previousStatus", previous.name(), "newStatus", request.getStatus().name(), "decisionId", saved.getId(), "reason", reason == null ? "" : reason));
        return ApprovalDecisionResponse.from(saved);
    }

    private Employee requireManager(UUID id) {
        return employeeRepository.findByIdAndRoleAndActiveTrue(id, EmployeeRole.MANAGER)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
    }

    private void validatePage(int page, int size) {
        if (page < 0) throw new ApprovalStateException("Page must be zero or greater");
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApprovalStateException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
