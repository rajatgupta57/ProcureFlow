package com.procureflow.purchaseorder;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.processing.InvoiceExtractedItemRepository;
import com.procureflow.invoice.processing.MoneyComparison;
import com.procureflow.purchaseorder.exception.PurchaseOrderNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recalculates Purchase Order lifecycle status (SENT, PARTIALLY_BILLED, COMPLETED)
 * from eligible VERIFIED invoices, configured monetary rounding tolerance,
 * and remaining ordered line-item quantities.
 */
@Service
public class PurchaseOrderLifecycleService {
    private final PurchaseOrderRepository purchaseOrders;
    private final InvoiceRepository invoices;
    private final InvoiceExtractedItemRepository extractedItems;
    private final MoneyComparison money;
    private final AuditService audit;

    public PurchaseOrderLifecycleService(
            PurchaseOrderRepository purchaseOrders,
            InvoiceRepository invoices,
            InvoiceExtractedItemRepository extractedItems,
            MoneyComparison money,
            AuditService audit) {
        this.purchaseOrders = purchaseOrders;
        this.invoices = invoices;
        this.extractedItems = extractedItems;
        this.money = money;
        this.audit = audit;
    }

    @Transactional
    public PurchaseOrderStatus recalculateForPurchaseOrder(UUID purchaseOrderId, UUID actorId) {
        PurchaseOrder po = purchaseOrders.findByIdForUpdate(purchaseOrderId)
                .orElseThrow(() -> new PurchaseOrderNotFoundException(purchaseOrderId));

        if (po.getStatus() == PurchaseOrderStatus.CREATED || po.getStatus() == PurchaseOrderStatus.CANCELLED) {
            return po.getStatus();
        }

        BigDecimal tolerance = money.getRoundingTolerance();
        long verifiedCount = invoices.countVerifiedInvoicesForPo(purchaseOrderId);
        BigDecimal verifiedAmount = nonNullZero(invoices.sumVerifiedInvoiceAmountsForPo(purchaseOrderId));

        PurchaseOrderStatus targetStatus;
        if (verifiedCount == 0 || verifiedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            targetStatus = PurchaseOrderStatus.SENT;
        } else {
            boolean amountComplete = verifiedAmount.compareTo(po.getTotalAmount()) >= 0
                    || money.matchesWithinTolerance(po.getTotalAmount(), verifiedAmount, tolerance);
            boolean allQuantitiesBilled = areAllQuantitiesBilled(po);
            targetStatus = (amountComplete && allQuantitiesBilled)
                    ? PurchaseOrderStatus.COMPLETED
                    : PurchaseOrderStatus.PARTIALLY_BILLED;
        }

        if (po.getStatus() != targetStatus) {
            PurchaseOrderStatus previous = po.getStatus();
            po.applyLifecycleStatus(targetStatus);
            purchaseOrders.saveAndFlush(po);
            audit.record(actorId, AuditAction.PURCHASE_ORDER_STATUS_CHANGED, "PURCHASE_ORDER", po.getId(), Map.of(
                    "previousStatus", previous.name(),
                    "newStatus", targetStatus.name(),
                    "trigger", "INVOICE_LIFECYCLE_RECALCULATION",
                    "verifiedBilledAmount", verifiedAmount.setScale(2, RoundingMode.HALF_UP)));
        }
        return targetStatus;
    }

    private boolean areAllQuantitiesBilled(PurchaseOrder po) {
        List<PurchaseOrderItem> poItems = po.getItems();
        if (poItems.isEmpty()) {
            return false;
        }
        Map<UUID, BigDecimal> billedByItemId = new HashMap<>();
        for (Object[] row : extractedItems.sumVerifiedBilledQuantitiesByPoItem(po.getId())) {
            UUID poItemId = row[0] instanceof UUID uuid ? uuid : UUID.fromString(row[0].toString());
            BigDecimal qty = row[1] instanceof BigDecimal bd ? bd : new BigDecimal(row[1].toString());
            billedByItemId.put(poItemId, qty);
        }
        return poItems.stream().allMatch(item ->
                billedByItemId.getOrDefault(item.getId(), BigDecimal.ZERO)
                        .compareTo(item.getQuantity()) >= 0);
    }

    private BigDecimal nonNullZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
