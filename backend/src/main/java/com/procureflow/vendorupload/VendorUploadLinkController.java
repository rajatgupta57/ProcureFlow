package com.procureflow.vendorupload;

import com.procureflow.invoice.dto.InvoiceResponse;
import com.procureflow.vendorupload.dto.VendorInvoiceSubmission;
import com.procureflow.vendorupload.dto.VendorUploadLinkResponse;
import com.procureflow.vendorupload.dto.VendorUploadLinkStatus;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.procureflow.auth.AuthPrincipal;

@RestController
@RequestMapping("/api/v1")
public class VendorUploadLinkController {
    private final VendorUploadLinkService service;
    public VendorUploadLinkController(VendorUploadLinkService service) { this.service = service; }

    @PostMapping("/purchase-orders/{poId}/vendor-upload-link") @PreAuthorize("hasRole('FINANCE')")
    public VendorUploadLinkResponse generate(@AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID poId) {
        return service.generate(actor.id(), poId, false);
    }
    @PostMapping("/purchase-orders/{poId}/vendor-upload-link/regenerate") @PreAuthorize("hasRole('FINANCE')")
    public VendorUploadLinkResponse regenerate(@AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID poId) {
        return service.generate(actor.id(), poId, true);
    }
    @GetMapping("/purchase-orders/{poId}/vendor-upload-link") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')")
    public VendorUploadLinkStatus status(@AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID poId) {
        return service.status(actor.id(), poId);
    }
    @PostMapping("/purchase-orders/{poId}/vendor-upload-link/revoke") @PreAuthorize("hasRole('FINANCE')")
    public VendorUploadLinkStatus revoke(@AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID poId) {
        return service.revoke(actor.id(), poId);
    }
    @GetMapping("/vendor-upload/{token}")
    public VendorUploadLinkStatus validate(@PathVariable String token) { return service.validate(token); }
    @PostMapping(value = "/vendor-upload/{token}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<InvoiceResponse> upload(@PathVariable String token,
            @Valid @RequestPart("invoice") VendorInvoiceSubmission invoice,
            @RequestPart("file") MultipartFile file) {
        InvoiceResponse response = service.upload(token, invoice, file);
        return ResponseEntity.created(URI.create("/api/v1/invoices/" + response.id())).body(response);
    }
}
