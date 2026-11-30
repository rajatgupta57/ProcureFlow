package com.procureflow.invoice;

import com.procureflow.invoice.dto.InvoicePageResponse;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.dto.InvoiceResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.procureflow.auth.AuthPrincipal;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {
    private final InvoiceService service;
    public InvoiceController(InvoiceService service) { this.service = service; }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('FINANCE')")
    public ResponseEntity<InvoiceResponse> register(@AuthenticationPrincipal AuthPrincipal actor,
            @Valid @RequestPart("invoice") InvoiceRequest request, @RequestPart("file") MultipartFile file) {
        InvoiceResponse result = service.register(actor.id(), request, file);
        return ResponseEntity.created(URI.create("/api/v1/invoices/" + result.id())).body(result);
    }

    @GetMapping @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public InvoicePageResponse list(@RequestParam(required = false) UUID purchaseOrderId,
            @RequestParam(required = false) UUID vendorId, @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(purchaseOrderId, vendorId, status, page, size);
    }
    @GetMapping("/{id}") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public InvoiceResponse get(@PathVariable UUID id) { return service.getById(id); }
    @GetMapping("/{id}/file") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public ResponseEntity<Resource> download(@PathVariable UUID id) {
        InvoiceService.DownloadedInvoice invoice = service.download(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeName(invoice.fileName()) + "\"")
                .body(invoice.resource());
    }
    @PatchMapping("/{id}/status") @PreAuthorize("hasRole('FINANCE')")
    public InvoiceResponse status(@AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID id,
            @RequestParam InvoiceStatus status) { return service.updateStatus(actor.id(), id, status); }
    private String safeName(String name) { return name.replaceAll("[\\r\\n\\\"]", "_"); }
}
