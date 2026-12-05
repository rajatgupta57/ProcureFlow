package com.procureflow.invoice.processing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.Invoice;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.invoice.exception.InvoiceNotFoundException;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderItem;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.exception.PurchaseOrderNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages short, isolated transactions for invoice extraction state transitions
 * and PO-locked cumulative matching so external Gemini HTTP calls never hold DB locks.
 */
@Service
public class InvoiceProcessingStateService {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final InvoiceRepository invoices;
    private final InvoiceExtractionRepository extractions;
    private final InvoiceExtractedItemRepository extractedItems;
    private final InvoiceDiscrepancyRepository discrepancies;
    private final PurchaseOrderRepository purchaseOrders;
    private final EmployeeRepository employees;
    private final AuditService audit;
    private final MoneyComparison money;
    private final ObjectMapper mapper;

    public InvoiceProcessingStateService(
            InvoiceRepository invoices,
            InvoiceExtractionRepository extractions,
            InvoiceExtractedItemRepository extractedItems,
            InvoiceDiscrepancyRepository discrepancies,
            PurchaseOrderRepository purchaseOrders,
            EmployeeRepository employees,
            AuditService audit,
            MoneyComparison money) {
        this.invoices = invoices;
        this.extractions = extractions;
        this.extractedItems = extractedItems;
        this.discrepancies = discrepancies;
        this.purchaseOrders = purchaseOrders;
        this.employees = employees;
        this.audit = audit;
        this.money = money;
        this.mapper = new ObjectMapper().findAndRegisterModules();
    }

    @Transactional
    public ProcessingContext acquireProcessingLock(UUID userId, UUID invoiceId) {
        requireActiveFinance(userId);
        Invoice invoice = invoices.findById(invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        if (invoice.getStatus() == InvoiceStatus.VERIFIED || invoice.getStatus() == InvoiceStatus.REJECTED) {
            throw new InvoiceRuleException("Cannot process a " + invoice.getStatus().name() + " invoice");
        }

        InvoiceExtraction state = extractions.findByInvoiceIdForUpdate(invoiceId).orElse(null);
        if (state == null) {
            try {
                state = extractions.saveAndFlush(new InvoiceExtraction(invoiceId));
            } catch (DataIntegrityViolationException race) {
                throw new InvoiceRuleException("Invoice is already being processed", race);
            }
        }

        if (state.getStatus() == ExtractionStatus.PROCESSING) {
            Instant lockTimestamp = state.getUpdatedAt() != null ? state.getUpdatedAt() : state.getStartedAt();
            if (lockTimestamp != null && lockTimestamp.plus(Duration.ofSeconds(300)).isBefore(Instant.now())) {
                state.resetStaleProcessing();
            } else {
                throw new InvoiceRuleException("Invoice is already being processed");
            }
        }
        if (state.getStatus() != ExtractionStatus.PENDING_EXTRACTION
                && state.getStatus() != ExtractionStatus.EXTRACTION_FAILED) {
            throw new InvoiceRuleException("Invoice has already been processed");
        }

        state.start();
        extractions.saveAndFlush(state);
        return new ProcessingContext(invoice.getId(), invoice.getPurchaseOrderId(), invoice.getFileReference());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(UUID invoiceId, String safeMessage) {
        extractions.findByInvoiceIdForUpdate(invoiceId).ifPresent(state -> {
            if (state.getStatus() == ExtractionStatus.PROCESSING) {
                state.fail(safeMessage);
                extractions.saveAndFlush(state);
            }
        });
    }

    @Transactional
    public InvoiceExtraction completeProcessing(UUID userId, UUID invoiceId, InvoiceExtractionData data) {
        Invoice invoice = invoices.findById(invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        PurchaseOrder po = purchaseOrders.findByIdForUpdate(invoice.getPurchaseOrderId())
                .orElseThrow(() -> new PurchaseOrderNotFoundException(invoice.getPurchaseOrderId()));
        InvoiceExtraction state = extractions.findByInvoiceIdForUpdate(invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        if (state.getStatus() != ExtractionStatus.PROCESSING) {
            throw new InvoiceRuleException("Invoice extraction is no longer in PROCESSING state");
        }

        // Replace any previously extracted items and stale OPEN discrepancies on retry
        extractedItems.deleteByExtractionId(state.getId());
        discrepancies.deleteByInvoiceIdAndStatus(invoiceId, "OPEN");

        MatchResult result = match(invoice, po, state.getId(), data);
        if (!result.extractedItems().isEmpty()) {
            extractedItems.saveAll(result.extractedItems());
        }
        if (!result.discrepancies().isEmpty()) {
            discrepancies.saveAll(result.discrepancies());
        }

        try {
            state.complete(mapper.writeValueAsString(data), data.totalAmount(), !result.discrepancies().isEmpty());
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize extraction data", ex);
        }
        InvoiceExtraction completed = extractions.saveAndFlush(state);
        audit.record(userId, AuditAction.INVOICE_PROCESSED, "INVOICE", invoiceId, Map.of(
                "discrepancyCount", result.discrepancies().size(),
                "outcome", result.discrepancies().isEmpty() ? "NO_DISCREPANCIES" : "DISCREPANCIES_FOUND"));
        return completed;
    }

    private MatchResult match(Invoice invoice, PurchaseOrder po, UUID extractionId, InvoiceExtractionData d) {
        BigDecimal tolerance = money.getRoundingTolerance();
        List<InvoiceDiscrepancy> out = new ArrayList<>();
        List<InvoiceExtractedItem> itemsToSave = new ArrayList<>();

        compareText(out, invoice, "VENDOR_MISMATCH", po.getVendorName(), d.vendorName(),
                d.vendorName() != null && !po.getVendorName().equalsIgnoreCase(d.vendorName().trim()),
                "Extracted vendor differs from PO vendor");

        String expectedGstin = po.getVendor().getGstin();
        if (expectedGstin != null && !expectedGstin.isBlank()) {
            compareText(out, invoice, "GSTIN_MISMATCH", expectedGstin, d.vendorGstin(),
                    d.vendorGstin() != null && !expectedGstin.equalsIgnoreCase(d.vendorGstin().trim()),
                    "Extracted GSTIN differs from vendor record");
        }

        compareText(out, invoice, "PO_NUMBER_MISMATCH", po.getPoNumber(), d.poNumber(),
                d.poNumber() != null && !po.getPoNumber().equalsIgnoreCase(d.poNumber().trim()),
                "Extracted PO number differs from associated PO");

        compareText(out, invoice, "CURRENCY_MISMATCH", "INR", d.currency(),
                d.currency() != null && !"INR".equalsIgnoreCase(d.currency().trim()),
                "Invoice currency differs from supported currency");

        BigDecimal total = d.totalAmount();
        if (total != null) {
            if (!money.matchesWithinTolerance(invoice.getInvoiceAmount(), total, tolerance)) {
                out.add(new InvoiceDiscrepancy(invoice.getId(), "INVOICE_AMOUNT_MISMATCH",
                        invoice.getInvoiceAmount().toPlainString(), total.toPlainString(),
                        "Extracted invoice total differs from the registered invoice amount"));
            }
            BigDecimal priorTotal = nonNullZero(extractions.sumExtractedTotalsForPo(po.getId(), invoice.getId()));
            BigDecimal cumulativeBilled = priorTotal.add(total);
            if (money.exceedsStrict(cumulativeBilled, po.getTotalAmount())) {
                out.add(new InvoiceDiscrepancy(invoice.getId(), "EXCEEDS_PO_BALANCE",
                        po.getTotalAmount().toPlainString(), cumulativeBilled.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                        "Cumulative invoice totals exceed PO amount"));
            }
        } else {
            out.add(new InvoiceDiscrepancy(invoice.getId(), "UNVERIFIABLE_TOTAL",
                    po.getTotalAmount().toPlainString(), null, "Invoice total was not extracted"));
        }

        if (d.taxAmount() == null) {
            out.add(new InvoiceDiscrepancy(invoice.getId(), "UNVERIFIABLE_TAX",
                    po.getTaxAmount().toPlainString(), null, "Invoice tax amount was not extracted"));
        } else {
            BigDecimal priorTax = nonNullZero(extractions.sumExtractedTaxesForPo(po.getId(), invoice.getId()));
            BigDecimal cumulativeTax = priorTax.add(d.taxAmount());
            if (total != null && money.matchesWithinTolerance(po.getTotalAmount(), total, tolerance) && priorTax.signum() == 0) {
                if (!money.matchesWithinTolerance(po.getTaxAmount(), d.taxAmount(), tolerance)) {
                    out.add(new InvoiceDiscrepancy(invoice.getId(), "TAX_MISMATCH",
                            po.getTaxAmount().toPlainString(), d.taxAmount().toPlainString(),
                            "Invoice tax differs from PO tax"));
                }
            } else if (money.exceedsStrict(cumulativeTax, po.getTaxAmount())) {
                out.add(new InvoiceDiscrepancy(invoice.getId(), "TAX_MISMATCH",
                        po.getTaxAmount().toPlainString(), cumulativeTax.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                        "Cumulative invoice tax exceeds PO tax"));
            }
        }

        if (d.lineItems().isEmpty()) {
            out.add(new InvoiceDiscrepancy(invoice.getId(), "UNVERIFIABLE_LINE_ITEMS",
                    null, null, "Invoice line items were unavailable for comparison"));
        } else {
            Map<UUID, BigDecimal> currentInvoiceQtyByPoItem = new HashMap<>();
            for (var item : d.lineItems()) {
                PurchaseOrderItem match = findMatchingPoItem(po, item.description());
                itemsToSave.add(new InvoiceExtractedItem(
                        extractionId,
                        match != null ? match.getId() : null,
                        item.description(),
                        item.quantity(),
                        item.unitPrice(),
                        item.taxRate(),
                        item.lineTotal()));

                if (match == null) {
                    out.add(new InvoiceDiscrepancy(invoice.getId(), "UNEXPECTED_ITEM",
                            null, item.description(), "Invoice item does not match a PO item"));
                    continue;
                }
                if (item.quantity() == null || item.unitPrice() == null) {
                    out.add(new InvoiceDiscrepancy(invoice.getId(), "UNVERIFIABLE_LINE_ITEM",
                            match.getQuantity() + " @ " + match.getUnitPrice(), null,
                            "Invoice quantity or unit price is missing"));
                    continue;
                }

                BigDecimal priorQty = nonNullZero(
                        extractedItems.sumBilledQuantityForPoItem(match.getId(), invoice.getId()));
                BigDecimal remainingQty = match.getQuantity().subtract(priorQty);
                BigDecimal newCumulativeQty = currentInvoiceQtyByPoItem
                        .getOrDefault(match.getId(), BigDecimal.ZERO)
                        .add(item.quantity());
                currentInvoiceQtyByPoItem.put(match.getId(), newCumulativeQty);

                if (priorQty.add(newCumulativeQty).compareTo(match.getQuantity()) > 0) {
                    out.add(new InvoiceDiscrepancy(invoice.getId(), "QUANTITY_OVERRUN",
                            remainingQty.max(BigDecimal.ZERO).toPlainString(),
                            newCumulativeQty.toPlainString(),
                            "Invoice quantity exceeds remaining unbilled PO quantity"));
                }

                if (!money.matchesWithinTolerance(match.getUnitPrice(), item.unitPrice(), tolerance)) {
                    out.add(new InvoiceDiscrepancy(invoice.getId(), "PRICE_VARIANCE",
                            match.getUnitPrice().toPlainString(), item.unitPrice().toPlainString(),
                            "Invoice unit price differs from PO"));
                }

                BigDecimal expectedLineSubtotal = item.quantity().multiply(item.unitPrice());
                BigDecimal taxRate = item.taxRate() != null ? item.taxRate() : match.getTaxRate();
                BigDecimal expectedLineTax = expectedLineSubtotal.multiply(taxRate)
                        .divide(HUNDRED, 2, RoundingMode.HALF_UP);
                BigDecimal expectedLineTotal = expectedLineSubtotal.add(expectedLineTax)
                        .setScale(2, RoundingMode.HALF_UP);

                if (item.lineTotal() == null) {
                    out.add(new InvoiceDiscrepancy(invoice.getId(), "UNVERIFIABLE_LINE_TOTAL",
                            expectedLineTotal.toPlainString(), null, "Invoice line total is missing"));
                } else if (!money.matchesWithinTolerance(expectedLineTotal, item.lineTotal(), tolerance)) {
                    out.add(new InvoiceDiscrepancy(invoice.getId(), "LINE_TOTAL_MISMATCH",
                            expectedLineTotal.toPlainString(), item.lineTotal().toPlainString(),
                            "Invoice line total differs from expected line amount"));
                }
            }
        }
        return new MatchResult(out, itemsToSave);
    }

    private PurchaseOrderItem findMatchingPoItem(PurchaseOrder po, String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String normalized = description.trim();
        return po.getItems().stream()
                .filter(p -> p.getItemName().equalsIgnoreCase(normalized)
                        || (p.getDescription() != null && p.getDescription().equalsIgnoreCase(normalized)))
                .findFirst()
                .orElse(null);
    }

    private void compareText(List<InvoiceDiscrepancy> out, Invoice invoice, String type,
            String expected, String actual, boolean mismatch, String description) {
        if (actual == null || actual.isBlank()) {
            out.add(new InvoiceDiscrepancy(invoice.getId(), "UNVERIFIABLE_" + type, expected, null,
                    description + "; extracted value is missing"));
        } else if (mismatch) {
            out.add(new InvoiceDiscrepancy(invoice.getId(), type, expected, actual, description));
        }
    }

    private BigDecimal nonNullZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private void requireActiveFinance(UUID id) {
        if (!employees.existsByIdAndRoleAndActiveTrue(id, EmployeeRole.FINANCE)) {
            throw new InvoiceRuleException("An active Finance user is required");
        }
    }

    public record ProcessingContext(UUID invoiceId, UUID purchaseOrderId, String fileReference) { }

    private record MatchResult(List<InvoiceDiscrepancy> discrepancies, List<InvoiceExtractedItem> extractedItems) { }
}
