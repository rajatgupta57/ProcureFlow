package com.procureflow.vendorupload;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.InvoiceService;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.dto.InvoiceResponse;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaseorder.exception.PurchaseOrderNotFoundException;
import com.procureflow.vendorupload.dto.VendorInvoiceSubmission;
import com.procureflow.vendorupload.dto.VendorSubmittedInvoiceSummary;
import com.procureflow.vendorupload.dto.VendorUploadLinkResponse;
import com.procureflow.vendorupload.dto.VendorUploadLinkStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional(readOnly = true)
public class VendorUploadLinkService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final UUID ANONYMOUS_VENDOR_ACTOR = new UUID(0L, 0L);
    private final VendorUploadLinkRepository links;
    private final PurchaseOrderRepository purchaseOrders;
    private final EmployeeRepository employees;
    private final InvoiceService invoices;
    private final InvoiceRepository invoiceRepository;
    private final AuditService audit;

    public VendorUploadLinkService(VendorUploadLinkRepository links, PurchaseOrderRepository purchaseOrders,
            EmployeeRepository employees, InvoiceService invoices, InvoiceRepository invoiceRepository,
            AuditService audit) {
        this.links = links; this.purchaseOrders = purchaseOrders; this.employees = employees;
        this.invoices = invoices; this.invoiceRepository = invoiceRepository; this.audit = audit;
    }

    @Transactional
    public VendorUploadLinkResponse generate(UUID financeId, UUID poId, boolean regeneration) {
        requireFinance(financeId);
        PurchaseOrder po = purchaseOrders.findByIdForUpdate(poId).orElseThrow(() -> new PurchaseOrderNotFoundException(poId));
        ensureEligible(po);
        links.findFirstByPurchaseOrderIdAndStatusOrderByCreatedAtDesc(poId, "ACTIVE").ifPresent(old -> {
            old.revoke(Instant.now());
            audit.record(financeId, AuditAction.VENDOR_UPLOAD_LINK_REVOKED, "VENDOR_UPLOAD_LINK", old.getId(),
                    Map.of("purchaseOrderId", poId, "reason", "REGENERATED"));
        });
        String raw = newToken();
        Instant now = Instant.now();
        VendorUploadLink saved = links.saveAndFlush(new VendorUploadLink(UUID.randomUUID(), poId, hash(raw), financeId,
                now, now.plus(30, ChronoUnit.DAYS)));
        audit.record(financeId, regeneration ? AuditAction.VENDOR_UPLOAD_LINK_REGENERATED : AuditAction.VENDOR_UPLOAD_LINK_CREATED,
                "VENDOR_UPLOAD_LINK", saved.getId(), Map.of("purchaseOrderId", poId, "expiresAt", saved.getExpiresAt()));
        return new VendorUploadLinkResponse(poId, saved.getStatus(), saved.getExpiresAt(), "/api/v1/vendor-upload/" + raw);
    }

    public VendorUploadLinkStatus status(UUID actorId, UUID poId) {
        requireStatusViewer(actorId);
        if (!purchaseOrders.existsById(poId)) throw new PurchaseOrderNotFoundException(poId);
        return links.findFirstByPurchaseOrderIdAndStatusOrderByCreatedAtDesc(poId, "ACTIVE")
                .map(link -> new VendorUploadLinkStatus(poId, active(link) ? "ACTIVE" : "EXPIRED", link.getExpiresAt()))
                .orElse(new VendorUploadLinkStatus(poId, "NONE", null));
    }

    @Transactional
    public VendorUploadLinkStatus revoke(UUID financeId, UUID poId) {
        requireFinance(financeId);
        purchaseOrders.findByIdForUpdate(poId).orElseThrow(() -> new PurchaseOrderNotFoundException(poId));
        VendorUploadLink link = links.findFirstByPurchaseOrderIdAndStatusOrderByCreatedAtDesc(poId, "ACTIVE").orElse(null);
        if (link != null) {
            link.revoke(Instant.now()); links.saveAndFlush(link);
            audit.record(financeId, AuditAction.VENDOR_UPLOAD_LINK_REVOKED, "VENDOR_UPLOAD_LINK", link.getId(), Map.of("purchaseOrderId", poId));
        }
        return new VendorUploadLinkStatus(poId, "REVOKED", link == null ? null : link.getExpiresAt());
    }

    public VendorUploadLinkStatus validate(String token) {
        VendorUploadLink link = resolve(token);
        PurchaseOrder po = purchaseOrders.findById(link.getPurchaseOrderId()).orElseThrow(this::invalidToken);
        ensurePublicEligible(link, po);
        List<VendorSubmittedInvoiceSummary> priorInvoices = invoiceRepository
                .findAllByPurchaseOrder_IdOrderByCreatedAtDesc(po.getId())
                .stream()
                .map(VendorSubmittedInvoiceSummary::from)
                .toList();
        return new VendorUploadLinkStatus(
                po.getId(),
                "ACTIVE",
                link.getExpiresAt(),
                po.getPoNumber(),
                po.getVendorName(),
                po.getTotalAmount(),
                priorInvoices);
    }

    @Transactional
    public InvoiceResponse upload(String token, VendorInvoiceSubmission submission, MultipartFile file) {
        VendorUploadLink link = resolve(token);
        PurchaseOrder po = purchaseOrders.findByIdForUpdate(link.getPurchaseOrderId()).orElseThrow(this::invalidToken);
        ensurePublicEligible(link, po);
        InvoiceRequest request = new InvoiceRequest(submission.invoiceNumber(), po.getId(), submission.invoiceDate(),
                submission.dueDate(), submission.invoiceAmount(), submission.taxAmount());
        InvoiceResponse response = invoices.registerFromVendorLink(ANONYMOUS_VENDOR_ACTOR, po.getId(), request, file);
        audit.record(ANONYMOUS_VENDOR_ACTOR, AuditAction.VENDOR_INVOICE_UPLOADED, "INVOICE", response.id(),
                Map.of("purchaseOrderId", po.getId(), "invoiceId", response.id(), "actorType", "ANONYMOUS_VENDOR"));
        return response;
    }

    private VendorUploadLink resolve(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw invalidToken();
        String submittedHash = hash(token);
        VendorUploadLink link = links.findByTokenHash(submittedHash).orElseThrow(this::invalidToken);
        if (!MessageDigest.isEqual(link.getTokenHash().getBytes(StandardCharsets.US_ASCII), submittedHash.getBytes(StandardCharsets.US_ASCII)))
            throw invalidToken();
        return link;
    }
    private boolean active(VendorUploadLink link) { return "ACTIVE".equals(link.getStatus()) && link.getExpiresAt().isAfter(Instant.now()); }
    private void ensurePublicEligible(VendorUploadLink link, PurchaseOrder po) {
        if (!active(link) || (po.getStatus() != PurchaseOrderStatus.SENT && po.getStatus() != PurchaseOrderStatus.PARTIALLY_BILLED)) throw invalidToken();
    }
    private void ensureEligible(PurchaseOrder po) {
        if (po.getStatus() != PurchaseOrderStatus.SENT && po.getStatus() != PurchaseOrderStatus.PARTIALLY_BILLED)
            throw new InvoiceRuleException("Upload links can only be generated for SENT or PARTIALLY_BILLED purchase orders");
    }
    private void requireFinance(UUID id) {
        if (!employees.existsByIdAndRoleAndActiveTrue(id, EmployeeRole.FINANCE)) throw new InvoiceRuleException("An active Finance user is required");
    }
    private void requireStatusViewer(UUID id) {
        if (!employees.existsByIdAndRoleInAndActiveTrue(id, List.of(EmployeeRole.FINANCE, EmployeeRole.AUDITOR, EmployeeRole.ADMIN))) {
            throw new InvoiceRuleException("An active Finance, Auditor, or Admin user is required");
        }
    }
    private InvoiceRuleException invalidToken() { return new InvoiceRuleException("This upload link is invalid or unavailable"); }
    private String newToken() { byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes); return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
    private String hash(String token) {
        try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
