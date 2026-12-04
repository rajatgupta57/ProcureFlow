package com.procureflow.invoice.processing;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.FileStorageService;
import com.procureflow.invoice.exception.InvoiceNotFoundException;
import com.procureflow.invoice.exception.InvoiceRuleException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceProcessingService {
    private final InvoiceExtractionRepository extractions;
    private final InvoiceDiscrepancyRepository discrepancies;
    private final EmployeeRepository employees;
    private final FileStorageService storage;
    private final GeminiInvoiceExtractor gemini;
    private final InvoiceProcessingStateService stateService;
    private final AuditService audit;

    public InvoiceProcessingService(
            InvoiceExtractionRepository extractions,
            InvoiceDiscrepancyRepository discrepancies,
            EmployeeRepository employees,
            FileStorageService storage,
            GeminiInvoiceExtractor gemini,
            InvoiceProcessingStateService stateService,
            AuditService audit) {
        this.extractions = extractions;
        this.discrepancies = discrepancies;
        this.employees = employees;
        this.storage = storage;
        this.gemini = gemini;
        this.stateService = stateService;
        this.audit = audit;
    }

    /**
     * Runs invoice extraction and cumulative PO matching without holding DB locks
     * during external Gemini HTTP calls.
     */
    public InvoiceExtraction process(UUID userId, UUID invoiceId) {
        InvoiceProcessingStateService.ProcessingContext context =
                stateService.acquireProcessingLock(userId, invoiceId);
        try {
            Resource file = storage.load(context.fileReference());
            byte[] pdf;
            try (var in = file.getInputStream()) {
                pdf = in.readAllBytes();
            }
            InvoiceExtractionData data = gemini.extract(pdf);
            return stateService.completeProcessing(userId, invoiceId, data);
        } catch (Exception ex) {
            stateService.markFailed(invoiceId, "Invoice extraction or processing failed");
            throw new InvoiceRuleException("Invoice processing failed; retry is available", ex);
        }
    }

    @Transactional(readOnly = true)
    public InvoiceExtraction result(UUID invoiceId) {
        return extractions.findByInvoiceId(invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
    }

    @Transactional(readOnly = true)
    public List<InvoiceDiscrepancy> discrepancies(UUID invoiceId) {
        return discrepancies.findByInvoiceIdOrderByCreatedAt(invoiceId);
    }

    @Transactional(readOnly = true)
    public InvoiceDiscrepancy discrepancy(UUID id) {
        return discrepancies.findById(id)
                .orElseThrow(() -> new InvoiceRuleException("Discrepancy not found"));
    }

    @Transactional
    public InvoiceDiscrepancy resolve(UUID user, UUID id, String status, String notes) {
        if (!employees.existsByIdAndRoleAndActiveTrue(user, EmployeeRole.FINANCE)) {
            throw new InvoiceRuleException("An active Finance user is required");
        }
        if (notes == null || notes.isBlank()) {
            throw new InvoiceRuleException("Resolution notes are required");
        }
        if (!"RESOLVED".equals(status) && !"DISMISSED".equals(status)) {
            throw new InvoiceRuleException("Status must be RESOLVED or DISMISSED");
        }
        InvoiceDiscrepancy d = discrepancies.findByIdForUpdate(id)
                .orElseThrow(() -> new InvoiceRuleException("Discrepancy not found"));
        d.resolve(status, notes.trim(), user);
        InvoiceDiscrepancy saved = discrepancies.saveAndFlush(d);

        if (!discrepancies.existsByInvoiceIdAndStatus(saved.getInvoiceId(), "OPEN")) {
            extractions.findByInvoiceIdForUpdate(saved.getInvoiceId())
                    .ifPresent(extraction -> {
                        extraction.markResolved();
                        extractions.saveAndFlush(extraction);
                    });
        }

        audit.record(user, AuditAction.DISCREPANCY_RESOLVED, "INVOICE", saved.getInvoiceId(),
                Map.of("discrepancyId", id, "status", status, "justification", notes.trim()));
        return saved;
    }
}
