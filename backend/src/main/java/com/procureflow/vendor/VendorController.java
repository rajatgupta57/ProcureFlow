package com.procureflow.vendor;

import com.procureflow.vendor.dto.VendorRequest;
import com.procureflow.vendor.dto.VendorResponse;
import com.procureflow.vendor.dto.VendorSummaryResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/vendors")
public class VendorController {
    private final VendorService vendorService;

    public VendorController(VendorService vendorService) { this.vendorService = vendorService; }

    @PostMapping
    @PreAuthorize("hasAnyRole('FINANCE','ADMIN')")
    public ResponseEntity<VendorResponse> create(@Valid @RequestBody VendorRequest request) {
        VendorResponse response = vendorService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/vendors/" + response.id())).body(response);
    }

    @GetMapping @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')")
    public List<VendorResponse> listActive() { return vendorService.listActive(); }

    @GetMapping("/active")
    @PreAuthorize("hasAnyRole('EMPLOYEE','MANAGER','FINANCE','AUDITOR','ADMIN')")
    public List<VendorSummaryResponse> listActiveSummaries() {
        return vendorService.listActiveSummaries();
    }

    @GetMapping("/{id}") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')")
    public VendorResponse getById(@PathVariable UUID id) { return vendorService.getById(id); }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('FINANCE','ADMIN')")
    public VendorResponse update(@PathVariable UUID id, @Valid @RequestBody VendorRequest request) {
        return vendorService.update(id, request);
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasAnyRole('FINANCE','ADMIN')")
    public VendorResponse deactivate(@PathVariable UUID id) { return vendorService.deactivate(id); }
}
