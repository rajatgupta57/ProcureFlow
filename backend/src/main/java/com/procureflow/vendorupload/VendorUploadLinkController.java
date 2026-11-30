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

@RestController
@RequestMapping("/api/v1")
public class VendorUploadLinkController {
    private final VendorUploadLinkService service;
    public VendorUploadLinkController(VendorUploadLinkService service) { this.service = service; }

    @PostMapping("/purchase-orders/finance/{financeUserId}/{poId}/vendor-upload-link")
    public VendorUploadLinkResponse generate(@PathVariable UUID financeUserId, @PathVariable UUID poId) {
        return service.generate(financeUserId, poId, false);
    }
    @PostMapping("/purchase-orders/finance/{financeUserId}/{poId}/vendor-upload-link/regenerate")
    public VendorUploadLinkResponse regenerate(@PathVariable UUID financeUserId, @PathVariable UUID poId) {
        return service.generate(financeUserId, poId, true);
    }
    @GetMapping("/purchase-orders/finance/{financeUserId}/{poId}/vendor-upload-link")
    public VendorUploadLinkStatus status(@PathVariable UUID financeUserId, @PathVariable UUID poId) {
        return service.status(financeUserId, poId);
    }
    @PostMapping("/purchase-orders/finance/{financeUserId}/{poId}/vendor-upload-link/revoke")
    public VendorUploadLinkStatus revoke(@PathVariable UUID financeUserId, @PathVariable UUID poId) {
        return service.revoke(financeUserId, poId);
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
