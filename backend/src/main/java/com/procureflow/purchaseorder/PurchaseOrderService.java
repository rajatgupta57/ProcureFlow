package com.procureflow.purchaseorder;

import com.procureflow.employee.Employee;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestItem;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.purchaserequest.exception.PurchaseRequestNotFoundException;
import com.procureflow.purchaseorder.dto.PurchaseOrderPageResponse;
import com.procureflow.purchaseorder.dto.PurchaseOrderRequest;
import com.procureflow.purchaseorder.dto.PurchaseOrderResponse;
import com.procureflow.purchaseorder.exception.InvalidPurchaseOrderException;
import com.procureflow.purchaseorder.exception.PurchaseOrderNotFoundException;
import com.procureflow.purchaseorder.exception.PurchaseOrderStateException;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import com.procureflow.vendor.exception.VendorNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PurchaseOrderService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal MAX_MONEY = new BigDecimal("9999999999999.99");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseRequestRepository purchaseRequestRepository;
    private final VendorRepository vendorRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditService audit;

    public PurchaseOrderService(PurchaseOrderRepository purchaseOrderRepository,
            PurchaseRequestRepository purchaseRequestRepository, VendorRepository vendorRepository,
            EmployeeRepository employeeRepository, AuditService audit) {
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.purchaseRequestRepository = purchaseRequestRepository;
        this.vendorRepository = vendorRepository;
        this.employeeRepository = employeeRepository;
        this.audit = audit;
    }

    @Transactional
    public PurchaseOrderResponse create(UUID financeUserId, PurchaseOrderRequest request) {
        Employee creator = employeeRepository.findByIdAndRoleAndActiveTrue(financeUserId, EmployeeRole.FINANCE)
                .orElseThrow(() -> new EmployeeNotFoundException(financeUserId));
        PurchaseRequest purchaseRequest = purchaseRequestRepository.findByIdForUpdate(request.purchaseRequestId())
                .orElseThrow(() -> new PurchaseRequestNotFoundException(request.purchaseRequestId()));
        if (purchaseRequest.getStatus() != PurchaseRequestStatus.APPROVED) {
            throw new PurchaseOrderStateException("A purchase order can only be created from an approved request");
        }
        if (purchaseOrderRepository.existsByPurchaseRequest_IdAndStatusNot(
                purchaseRequest.getId(), PurchaseOrderStatus.CANCELLED)) {
            throw new PurchaseOrderStateException("A purchase order already exists for this purchase request");
        }
        PurchaseOrder replacesPo = resolveReplacedPurchaseOrder(purchaseRequest, request.replacesPurchaseOrderId());
        Vendor vendor = vendorRepository.findById(request.vendorId())
                .orElseThrow(() -> new VendorNotFoundException(request.vendorId()));
        if (!vendor.isActive()) throw new InvalidPurchaseOrderException("The selected vendor is inactive");

        List<PurchaseOrder.PurchaseOrderItemData> items = priceApprovedItems(purchaseRequest, request);
        BigDecimal subtotal = items.stream().map(item -> item.quantity().multiply(item.unitPrice())
                .setScale(2, RoundingMode.HALF_UP)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal taxAmount = items.stream().map(PurchaseOrder.PurchaseOrderItemData::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = subtotal.add(taxAmount).setScale(2, RoundingMode.HALF_UP);
        ensureSupportedAmount(subtotal);
        ensureSupportedAmount(taxAmount);
        ensureSupportedAmount(total);

        long sequence = purchaseOrderRepository.nextPurchaseOrderNumber();
        String poNumber = "PO-%d-%06d".formatted(Year.now(ZoneOffset.UTC).getValue(), sequence);
        PurchaseOrder order = new PurchaseOrder(UUID.randomUUID(), poNumber, purchaseRequest, replacesPo, vendor,
                creator, request.orderDate(), items, subtotal, taxAmount, total);
        PurchaseOrder saved = purchaseOrderRepository.saveAndFlush(order);
        audit.record(financeUserId, AuditAction.PURCHASE_ORDER_CREATED, "PURCHASE_ORDER", saved.getId(),
                java.util.Map.of("poNumber", saved.getPoNumber(), "purchaseRequestId", purchaseRequest.getId(), "vendorId", vendor.getId(), "status", saved.getStatus().name(), "totalAmount", saved.getTotalAmount()));
        if (replacesPo != null) {
            audit.record(financeUserId, AuditAction.PURCHASE_ORDER_REPLACED, "PURCHASE_ORDER", saved.getId(),
                    java.util.Map.of(
                            "poNumber", saved.getPoNumber(),
                            "replacesPurchaseOrderId", replacesPo.getId(),
                            "replacesPoNumber", replacesPo.getPoNumber(),
                            "purchaseRequestId", purchaseRequest.getId()));
        }
        return toResponse(saved);
    }

    public PurchaseOrderResponse getById(UUID id) {
        return purchaseOrderRepository.findById(id).map(this::toResponse)
                .orElseThrow(() -> new PurchaseOrderNotFoundException(id));
    }

    public PurchaseOrderResponse getByNumber(String poNumber) {
        return purchaseOrderRepository.findByPoNumber(poNumber).map(this::toResponse)
                .orElseThrow(() -> new PurchaseOrderNotFoundException(poNumber));
    }

    public PurchaseOrderPageResponse list(PurchaseOrderStatus status, UUID vendorId, UUID requestId,
            int page, int size) {
        validatePage(page, size);
        Page<PurchaseOrder> result = purchaseOrderRepository.search(status, vendorId, requestId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PurchaseOrderPageResponse(result.getContent().stream()
                .map(this::toResponse).toList(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    @Transactional
    public PurchaseOrderResponse updateStatus(UUID financeUserId, UUID orderId,
            PurchaseOrderStatus nextStatus) {
        requireFinance(financeUserId);
        PurchaseOrder order = purchaseOrderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new PurchaseOrderNotFoundException(orderId));
        PurchaseOrderStatus previous = order.getStatus();
        try {
            order.transitionTo(nextStatus);
        } catch (IllegalStateException exception) {
            throw new PurchaseOrderStateException(exception.getMessage());
        }
        PurchaseOrder saved = purchaseOrderRepository.saveAndFlush(order);
        audit.record(financeUserId, AuditAction.PURCHASE_ORDER_STATUS_CHANGED, "PURCHASE_ORDER", orderId,
                java.util.Map.of("previousStatus", previous.name(), "newStatus", saved.getStatus().name()));
        return toResponse(saved);
    }

    private PurchaseOrder resolveReplacedPurchaseOrder(PurchaseRequest purchaseRequest, UUID replacesPurchaseOrderId) {
        List<PurchaseOrder> priorOrders = purchaseOrderRepository
                .findAllByPurchaseRequest_IdOrderByCreatedAtDesc(purchaseRequest.getId());
        if (replacesPurchaseOrderId == null) {
            if (!priorOrders.isEmpty()) {
                throw new PurchaseOrderStateException(
                        "A cancelled purchase order exists for this request; specify replacesPurchaseOrderId to create a replacement");
            }
            return null;
        }
        PurchaseOrder previousPo = purchaseOrderRepository.findByIdForUpdate(replacesPurchaseOrderId)
                .orElseThrow(() -> new PurchaseOrderNotFoundException(replacesPurchaseOrderId));
        if (!previousPo.getPurchaseRequestId().equals(purchaseRequest.getId())) {
            throw new InvalidPurchaseOrderException(
                    "Replacement purchase order must reference a cancelled PO from the same purchase request");
        }
        if (previousPo.getStatus() != PurchaseOrderStatus.CANCELLED) {
            throw new PurchaseOrderStateException("Only a CANCELLED purchase order can be replaced");
        }
        if (purchaseOrderRepository.existsByReplacesPurchaseOrder_Id(previousPo.getId())) {
            throw new PurchaseOrderStateException("This cancelled purchase order has already been replaced");
        }
        return previousPo;
    }

    private PurchaseOrderResponse toResponse(PurchaseOrder order) {
        PurchaseOrder replacedBy = purchaseOrderRepository
                .findFirstByReplacesPurchaseOrder_IdOrderByCreatedAtDesc(order.getId())
                .orElse(null);
        return PurchaseOrderResponse.from(order, replacedBy);
    }

    private Employee requireFinance(UUID financeUserId) {
        return employeeRepository.findByIdAndRoleAndActiveTrue(financeUserId, EmployeeRole.FINANCE)
                .orElseThrow(() -> new EmployeeNotFoundException(financeUserId));
    }

    private List<PurchaseOrder.PurchaseOrderItemData> priceApprovedItems(PurchaseRequest purchaseRequest,
            PurchaseOrderRequest request) {
        Map<UUID, PurchaseRequestItem> approvedItems = purchaseRequest.getItems().stream()
                .collect(Collectors.toMap(PurchaseRequestItem::getId, Function.identity()));
        if (request.items().size() != approvedItems.size()) {
            throw new InvalidPurchaseOrderException("PO items must include every approved request item exactly once");
        }
        HashSet<UUID> suppliedIds = new HashSet<>();
        List<PurchaseOrder.PurchaseOrderItemData> result = new ArrayList<>();
        for (var price : request.items()) {
            if (!suppliedIds.add(price.purchaseRequestItemId())) {
                throw new InvalidPurchaseOrderException("A purchase request item cannot appear more than once");
            }
            PurchaseRequestItem approved = approvedItems.get(price.purchaseRequestItemId());
            if (approved == null) {
                throw new InvalidPurchaseOrderException("PO items must come from the approved purchase request");
            }
            BigDecimal quantity = approved.getQuantity();
            BigDecimal unitPrice = price.unitPrice().setScale(2, RoundingMode.UNNECESSARY);
            BigDecimal taxRate = price.taxRate().setScale(2, RoundingMode.UNNECESSARY);
            BigDecimal lineSubtotal = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTax = lineSubtotal.multiply(taxRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineSubtotal.add(lineTax).setScale(2, RoundingMode.HALF_UP);
            ensureSupportedAmount(lineSubtotal);
            ensureSupportedAmount(lineTax);
            ensureSupportedAmount(lineTotal);
            result.add(new PurchaseOrder.PurchaseOrderItemData(approved.getItemName(), approved.getDescription(),
                    quantity, unitPrice, taxRate, lineTax, lineTotal));
        }
        return List.copyOf(result);
    }

    private void ensureSupportedAmount(BigDecimal amount) {
        if (amount.compareTo(MAX_MONEY) > 0) {
            throw new InvalidPurchaseOrderException("Purchase order amount exceeds the supported precision");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) throw new InvalidPurchaseOrderException("Page must be zero or greater");
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPurchaseOrderException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
