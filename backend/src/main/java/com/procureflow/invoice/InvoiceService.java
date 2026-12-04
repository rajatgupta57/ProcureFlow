package com.procureflow.invoice;

import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.invoice.dto.InvoicePageResponse;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.dto.InvoiceResponse;
import com.procureflow.invoice.exception.InvoiceNotFoundException;
import com.procureflow.invoice.exception.InvoiceFileNotFoundException;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.invoice.processing.ExtractionStatus;
import com.procureflow.invoice.processing.InvoiceDiscrepancyRepository;
import com.procureflow.invoice.processing.InvoiceExtraction;
import com.procureflow.invoice.processing.InvoiceExtractionRepository;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderLifecycleService;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaseorder.exception.PurchaseOrderNotFoundException;
import com.procureflow.vendor.Vendor;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional(readOnly = true)
public class InvoiceService {
    public static final long MAX_FILE_SIZE = 10 * 1024 * 1024;
    private final InvoiceRepository invoices;
    private final PurchaseOrderRepository purchaseOrders;
    private final EmployeeRepository employees;
    private final FileStorageService storage;
    private final AuditService audit;
    private final InvoiceExtractionRepository extractions;
    private final InvoiceDiscrepancyRepository discrepancies;
    private final PurchaseOrderLifecycleService lifecycleService;

    public InvoiceService(InvoiceRepository invoices, PurchaseOrderRepository purchaseOrders,
            EmployeeRepository employees, FileStorageService storage, AuditService audit) {
        this(invoices, purchaseOrders, employees, storage, audit, null, null, null);
    }

    public InvoiceService(InvoiceRepository invoices, PurchaseOrderRepository purchaseOrders,
            EmployeeRepository employees, FileStorageService storage, AuditService audit,
            InvoiceExtractionRepository extractions, InvoiceDiscrepancyRepository discrepancies) {
        this(invoices, purchaseOrders, employees, storage, audit, extractions, discrepancies, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public InvoiceService(InvoiceRepository invoices, PurchaseOrderRepository purchaseOrders,
            EmployeeRepository employees, FileStorageService storage, AuditService audit,
            InvoiceExtractionRepository extractions, InvoiceDiscrepancyRepository discrepancies,
            PurchaseOrderLifecycleService lifecycleService) {
        this.invoices = invoices; this.purchaseOrders = purchaseOrders;
        this.employees = employees; this.storage = storage; this.audit = audit;
        this.extractions = extractions; this.discrepancies = discrepancies;
        this.lifecycleService = lifecycleService;
    }

    @Transactional
    public InvoiceResponse register(UUID financeUserId, InvoiceRequest request, MultipartFile file) {
        if (!employees.existsByIdAndRoleAndActiveTrue(financeUserId, EmployeeRole.FINANCE))
            throw new InvoiceRuleException("An active Finance user is required to upload an invoice");
        return registerForPurchaseOrder(financeUserId, request, file, false);
    }

    @Transactional
    public InvoiceResponse registerFromVendorLink(UUID actorId, UUID purchaseOrderId, InvoiceRequest request, MultipartFile file) {
        return registerForPurchaseOrder(actorId, new InvoiceRequest(request.invoiceNumber(), purchaseOrderId,
                request.invoiceDate(), request.dueDate(), request.invoiceAmount(), request.taxAmount()), file, true);
    }

    private InvoiceResponse registerForPurchaseOrder(UUID actorId, InvoiceRequest request, MultipartFile file, boolean vendorUpload) {
        validateFile(file);
        PurchaseOrder po = purchaseOrders.findByIdForUpdate(request.purchaseOrderId())
                .orElseThrow(() -> new PurchaseOrderNotFoundException(request.purchaseOrderId()));
        if (po.getStatus() != PurchaseOrderStatus.SENT && po.getStatus() != PurchaseOrderStatus.PARTIALLY_BILLED)
            throw new InvoiceRuleException("Invoices can only be registered against SENT or PARTIALLY_BILLED purchase orders");
        if (request.dueDate() != null && request.dueDate().isBefore(request.invoiceDate()))
            throw new InvoiceRuleException("Due date cannot be before invoice date");
        BigDecimal amount;
        BigDecimal tax;
        try {
            amount = request.invoiceAmount().setScale(2, RoundingMode.UNNECESSARY);
            tax = request.taxAmount() == null ? null : request.taxAmount().setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new InvoiceRuleException("Invoice monetary values support at most two decimal places", ex);
        }
        if (amount.precision() > 15 || (tax != null && tax.precision() > 15))
            throw new InvoiceRuleException("Invoice amount exceeds supported precision");
        Vendor vendor = po.getVendor();
        if (invoices.existsByVendor_IdAndInvoiceNumber(vendor.getId(), request.invoiceNumber().trim()))
            throw new InvoiceRuleException("Invoice number already exists for this vendor");
        FileStorageService.StoredFile stored;
        try { stored = storage.store(file); }
        catch (IOException ex) { throw new InvoiceRuleException("Could not store invoice PDF", ex); }
        Invoice invoice = new Invoice(UUID.randomUUID(), request.invoiceNumber().trim(), po, vendor,
                request.invoiceDate(), request.dueDate(), amount, tax, stored.reference(),
                stored.originalFileName(), stored.sizeBytes());
        try {
            Invoice saved = invoices.saveAndFlush(invoice);
            var auditDetails = new java.util.HashMap<String, Object>();
            auditDetails.put("purchaseOrderId", po.getId()); auditDetails.put("vendorId", vendor.getId());
            auditDetails.put("invoiceNumber", saved.getInvoiceNumber()); auditDetails.put("amount", saved.getInvoiceAmount());
            auditDetails.put("status", saved.getStatus().name());
            if (vendorUpload) auditDetails.put("uploadChannel", "VENDOR_LINK");
            audit.record(actorId, AuditAction.INVOICE_REGISTERED, "INVOICE", saved.getId(), auditDetails);
            return InvoiceResponse.from(saved);
        }
        catch (DataIntegrityViolationException ex) {
            try { storage.delete(stored.reference()); } catch (IOException ignored) { }
            throw new InvoiceRuleException("Invoice number already exists for this vendor", ex);
        } catch (RuntimeException ex) {
            try { storage.delete(stored.reference()); } catch (IOException ignored) { }
            throw ex;
        }
    }

    public InvoiceResponse getById(UUID id) { return InvoiceResponse.from(requireInvoice(id)); }

    public InvoicePageResponse list(UUID poId, UUID vendorId, InvoiceStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new InvoiceRuleException("Page must be >= 0 and size must be between 1 and 100");
        Page<Invoice> result = invoices.search(poId, vendorId, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new InvoicePageResponse(result.getContent().stream().map(InvoiceResponse::from).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    @Transactional
    public InvoiceResponse updateStatus(UUID financeUserId, UUID invoiceId, InvoiceStatus status) {
        if (!employees.existsByIdAndRoleAndActiveTrue(financeUserId, EmployeeRole.FINANCE))
            throw new InvoiceRuleException("An active Finance user is required to update invoice status");

        PurchaseOrder lockedPo = null;
        Invoice invoice;
        if (lifecycleService != null) {
            UUID poId = invoices.findPurchaseOrderIdById(invoiceId)
                    .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
            lockedPo = purchaseOrders.findByIdForUpdate(poId)
                    .orElseThrow(() -> new PurchaseOrderNotFoundException(poId));
            invoice = invoices.findByIdForUpdate(invoiceId)
                    .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        } else {
            invoice = requireInvoice(invoiceId);
            lockedPo = invoice.getPurchaseOrderForProcessing();
        }

        if (status == InvoiceStatus.VERIFIED) {
            if (lockedPo != null && (lockedPo.getStatus() == PurchaseOrderStatus.CANCELLED
                    || lockedPo.getStatus() == PurchaseOrderStatus.CREATED)) {
                throw new InvoiceRuleException(
                        "Cannot verify an invoice for a " + lockedPo.getStatus().name() + " purchase order");
            }
            ensureReadyForVerification(invoiceId);
        }
        InvoiceStatus previous = invoice.getStatus();
        try { invoice.transitionTo(status); }
        catch (IllegalStateException ex) { throw new InvoiceRuleException(ex.getMessage()); }
        Invoice saved = invoices.saveAndFlush(invoice);
        audit.record(financeUserId, AuditAction.INVOICE_STATUS_CHANGED, "INVOICE", invoiceId,
                java.util.Map.of("previousStatus", previous.name(), "newStatus", saved.getStatus().name()));
        if (lifecycleService != null && (status == InvoiceStatus.VERIFIED || status == InvoiceStatus.REJECTED)) {
            lifecycleService.recalculateForPurchaseOrder(lockedPo.getId(), financeUserId);
        }
        return InvoiceResponse.from(saved);
    }

    private void ensureReadyForVerification(UUID invoiceId) {
        if (extractions != null) {
            InvoiceExtraction extraction = extractions.findByInvoiceId(invoiceId)
                    .orElseThrow(() -> new InvoiceRuleException(
                            "Invoice must be extracted and matched before verification"));
            if (extraction.getStatus() != ExtractionStatus.MATCHED
                    && extraction.getStatus() != ExtractionStatus.RESOLVED) {
                throw new InvoiceRuleException(
                        "Invoice cannot be verified while extraction status is " + extraction.getStatus().name());
            }
        }
        if (discrepancies != null && discrepancies.existsByInvoiceIdAndStatus(invoiceId, "OPEN")) {
            throw new InvoiceRuleException(
                    "All open discrepancies must be resolved or dismissed before verifying the invoice");
        }
    }

    public DownloadedInvoice download(UUID id) {
        Invoice invoice = requireInvoice(id);
        try { return new DownloadedInvoice(storage.load(invoice.getFileReference()), invoice.getOriginalFileName()); }
        catch (IOException ex) { throw new InvoiceFileNotFoundException(id, ex); }
    }

    private Invoice requireInvoice(UUID id) { return invoices.findById(id).orElseThrow(() -> new InvoiceNotFoundException(id)); }
    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new InvoiceRuleException("Invoice PDF file is required");
        if (file.getSize() > MAX_FILE_SIZE) throw new InvoiceRuleException("Invoice PDF must not exceed 10 MB");
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"))
            throw new InvoiceRuleException("Only PDF files are accepted");
        try (var input = file.getInputStream()) {
            byte[] signature = input.readNBytes(5);
            if (!java.util.Arrays.equals(signature, "%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
                throw new InvoiceRuleException("Uploaded file is not a valid PDF");
        } catch (IOException ex) { throw new InvoiceRuleException("Could not read uploaded file", ex); }
    }
    public record DownloadedInvoice(Resource resource, String fileName) { }
}
