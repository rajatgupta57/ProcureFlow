package com.procureflow.purchaserequest;

import com.procureflow.employee.Employee;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditEvent;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.audit.AuditService;
import com.procureflow.audit.dto.AuditEventPageResponse;
import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.purchaserequest.dto.PurchaseRequestPageResponse;
import com.procureflow.purchaserequest.dto.PurchaseRequestRequest;
import com.procureflow.purchaserequest.dto.PurchaseRequestResponse;
import com.procureflow.purchaserequest.exception.InvalidPurchaseRequestException;
import com.procureflow.purchaserequest.exception.PurchaseRequestNotFoundException;
import com.procureflow.purchaserequest.exception.PurchaseRequestStateException;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import java.math.BigDecimal;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PurchaseRequestService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal MAX_MONEY = new BigDecimal("9999999999999.99");

    private final PurchaseRequestRepository purchaseRequestRepository;
    private final EmployeeRepository employeeRepository;
    private final VendorRepository vendorRepository;
    private final AuditService audit;
    private final AuditEventRepository auditEventRepository;

    public PurchaseRequestService(PurchaseRequestRepository purchaseRequestRepository,
            EmployeeRepository employeeRepository, VendorRepository vendorRepository, AuditService audit) {
        this(purchaseRequestRepository, employeeRepository, vendorRepository, audit, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public PurchaseRequestService(PurchaseRequestRepository purchaseRequestRepository,
            EmployeeRepository employeeRepository, VendorRepository vendorRepository, AuditService audit,
            AuditEventRepository auditEventRepository) {
        this.purchaseRequestRepository = purchaseRequestRepository;
        this.employeeRepository = employeeRepository;
        this.vendorRepository = vendorRepository;
        this.audit = audit;
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional
    public PurchaseRequestResponse create(UUID employeeId, PurchaseRequestRequest request) {
        Employee employee = findActiveEmployee(employeeId);
        Employee manager = findAssignedManager(employee);
        Vendor vendor = findActiveVendor(request.vendorId());
        var itemData = toItemData(request);
        long sequence = purchaseRequestRepository.nextRequestNumber();
        String requestNumber = "PR-%d-%06d".formatted(Year.now(ZoneOffset.UTC).getValue(), sequence);

        PurchaseRequest purchaseRequest = new PurchaseRequest(UUID.randomUUID(), requestNumber, employee, manager,
                vendor, request.title(), request.description(), request.requiredDate(), itemData);
        PurchaseRequest saved = purchaseRequestRepository.saveAndFlush(purchaseRequest);
        audit.record(employeeId, AuditAction.PURCHASE_REQUEST_CREATED, "PURCHASE_REQUEST", saved.getId(),
                java.util.Map.of("status", saved.getStatus().name(), "requestNumber", saved.getRequestNumber(), "vendorId", vendor.getId(), "itemCount", itemData.size()));
        return PurchaseRequestResponse.from(saved);
    }

    public PurchaseRequestPageResponse list(UUID employeeId, int page, int size) {
        findActiveEmployee(employeeId);
        validatePagination(page, size);

        Page<PurchaseRequest> result = purchaseRequestRepository.findAllByRequestedBy_Id(employeeId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return toPageResponse(result);
    }

    public PurchaseRequestPageResponse search(PurchaseRequestStatus status, UUID vendorId,
            boolean unconvertedOnly, int page, int size) {
        validatePagination(page, size);

        Page<PurchaseRequest> result = purchaseRequestRepository.searchForProcurement(
                status,
                vendorId,
                unconvertedOnly,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id"))));
        return toPageResponse(result);
    }

    private void validatePagination(int page, int size) {
        if (page < 0) throw new InvalidPurchaseRequestException("Page must be zero or greater");
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPurchaseRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private PurchaseRequestPageResponse toPageResponse(Page<PurchaseRequest> result) {
        return new PurchaseRequestPageResponse(result.getContent().stream()
                .map(PurchaseRequestResponse::from).toList(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    public PurchaseRequestResponse getById(UUID employeeId, UUID requestId) {
        findActiveEmployee(employeeId);
        return PurchaseRequestResponse.from(findOwnedRequest(employeeId, requestId));
    }

    public AuditEventPageResponse getActivity(UUID employeeId, UUID requestId, int page, int size) {
        findActiveEmployee(employeeId);
        validatePagination(page, size);
        findOwnedRequest(employeeId, requestId);
        if (auditEventRepository == null) {
            return new AuditEventPageResponse(List.of(), page, size, 0L, 0, true);
        }
        Page<AuditEvent> result = auditEventRepository.findByEntityTypeAndEntityIdOrderByOccurredAtDescIdDesc(
                "PURCHASE_REQUEST", requestId, PageRequest.of(page, size));
        var actorIds = result.getContent().stream().map(AuditEvent::getActorId).collect(java.util.stream.Collectors.toSet());
        var actorsById = actorIds.isEmpty()
                ? java.util.Map.<UUID, Employee>of()
                : employeeRepository.findAllById(actorIds).stream()
                        .collect(java.util.stream.Collectors.toMap(Employee::getId, java.util.function.Function.identity()));
        List<AuditEventResponse> items = result.getContent().stream()
                .map(event -> {
                    Employee actorUser = actorsById.get(event.getActorId());
                    return AuditEventResponse.from(
                            event,
                            actorUser != null ? actorUser.getFullName() : null,
                            actorUser != null ? actorUser.getEmail() : null);
                })
                .toList();
        return new AuditEventPageResponse(items, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    @Transactional
    public PurchaseRequestResponse update(UUID employeeId, UUID requestId, PurchaseRequestRequest request) {
        findActiveEmployee(employeeId);
        PurchaseRequest purchaseRequest = findOwnedRequest(employeeId, requestId);
        ensurePending(purchaseRequest, "updated");
        var before = java.util.Map.of("status", purchaseRequest.getStatus().name(), "vendorId", purchaseRequest.getVendorId(), "title", purchaseRequest.getTitle());
        Vendor vendor = findActiveVendor(request.vendorId());
        var itemData = toItemData(request);
        purchaseRequest.updateDetails(request.title(), request.description(), request.requiredDate(),
                itemData);
        purchaseRequest.updateVendor(vendor);
        PurchaseRequest saved = purchaseRequestRepository.saveAndFlush(purchaseRequest);
        audit.record(employeeId, AuditAction.PURCHASE_REQUEST_UPDATED, "PURCHASE_REQUEST", requestId,
                java.util.Map.of("previous", before, "new", java.util.Map.of("status", saved.getStatus().name(), "vendorId", vendor.getId(), "title", saved.getTitle())));
        return PurchaseRequestResponse.from(saved);
    }

    @Transactional
    public PurchaseRequestResponse cancel(UUID employeeId, UUID requestId) {
        findActiveEmployee(employeeId);
        PurchaseRequest purchaseRequest = findOwnedRequest(employeeId, requestId);
        ensurePending(purchaseRequest, "cancelled");
        PurchaseRequestStatus previous = purchaseRequest.getStatus();
        purchaseRequest.cancel();
        PurchaseRequest saved = purchaseRequestRepository.saveAndFlush(purchaseRequest);
        audit.record(employeeId, AuditAction.PURCHASE_REQUEST_CANCELLED, "PURCHASE_REQUEST", requestId,
                java.util.Map.of("previousStatus", previous.name(), "newStatus", saved.getStatus().name()));
        return PurchaseRequestResponse.from(saved);
    }

    private Employee findActiveEmployee(UUID id) {
        return employeeRepository.findByIdAndRoleAndActiveTrue(id, EmployeeRole.EMPLOYEE)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
    }

    private Employee findAssignedManager(Employee employee) {
        UUID managerId = employee.getManagerId();
        if (managerId == null) {
            throw new InvalidPurchaseRequestException("Employee has no assigned manager");
        }
        if (employee.getId().equals(managerId)) {
            throw new InvalidPurchaseRequestException("An employee cannot be their own assigned manager");
        }
        return employeeRepository.findByIdAndRoleAndActiveTrue(managerId, EmployeeRole.MANAGER)
                .orElseThrow(() -> new InvalidPurchaseRequestException(
                        "Employee's assigned manager is missing or inactive"));
    }

    private Vendor findActiveVendor(UUID vendorId) {
        return vendorRepository.findById(vendorId).filter(Vendor::isActive)
                .orElseThrow(() -> new InvalidPurchaseRequestException("Active preferred vendor not found"));
    }

    private PurchaseRequest findOwnedRequest(UUID employeeId, UUID requestId) {
        return purchaseRequestRepository.findByIdAndRequestedBy_Id(requestId, employeeId)
                .orElseThrow(() -> new PurchaseRequestNotFoundException(requestId));
    }

    private void ensurePending(PurchaseRequest request, String action) {
        if (request.getStatus() != PurchaseRequestStatus.PENDING_APPROVAL) {
            throw new PurchaseRequestStateException("Only pending requests can be " + action);
        }
    }

    private List<PurchaseRequest.PurchaseRequestItemData> toItemData(PurchaseRequestRequest request) {
        BigDecimal total = BigDecimal.ZERO;
        List<PurchaseRequest.PurchaseRequestItemData> items = new ArrayList<>();
        for (var item : request.items()) {
            BigDecimal lineTotal = item.quantity().multiply(item.estimatedUnitPrice())
                    .setScale(2, java.math.RoundingMode.HALF_UP);
            if (lineTotal.compareTo(MAX_MONEY) > 0) {
                throw new InvalidPurchaseRequestException("An estimated line total exceeds the supported amount");
            }
            total = total.add(lineTotal);
            if (total.compareTo(MAX_MONEY) > 0) {
                throw new InvalidPurchaseRequestException("Estimated request total exceeds the supported amount");
            }
            items.add(new PurchaseRequest.PurchaseRequestItemData(item.itemName(), item.description(),
                    item.quantity(), item.estimatedUnitPrice()));
        }
        return List.copyOf(items);
    }
}
