package com.procureflow.vendor;

import com.procureflow.auth.AuthPrincipal;
import com.procureflow.vendor.dto.VendorPageResponse;
import com.procureflow.vendor.dto.VendorRequest;
import com.procureflow.vendor.dto.VendorResponse;
import com.procureflow.vendor.dto.VendorSummaryResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vendors")
public class VendorController {
    private final VendorService vendorService;

    public VendorController(VendorService vendorService) { this.vendorService = vendorService; }

    @PostMapping
    @PreAuthorize("hasAnyRole('FINANCE','ADMIN')")
    public ResponseEntity<VendorResponse> create(
            @AuthenticationPrincipal AuthPrincipal actor,
            @Valid @RequestBody VendorRequest request) {
        VendorResponse response = vendorService.create(actor != null ? actor.id() : null, request);
        return ResponseEntity.created(URI.create("/api/v1/vendors/" + response.id())).body(response);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')")
    public List<VendorResponse> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search) {
        return vendorService.list(active, search);
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')")
    public VendorPageResponse search(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return vendorService.searchPaged(active, search, page, size);
    }

    @GetMapping("/active")
    @PreAuthorize("hasAnyRole('EMPLOYEE','MANAGER','FINANCE','AUDITOR','ADMIN')")
    public List<VendorSummaryResponse> listActiveSummaries() {
        return vendorService.listActiveSummaries();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')")
    public VendorResponse getById(@PathVariable UUID id) { return vendorService.getById(id); }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('FINANCE','ADMIN')")
    public VendorResponse update(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id,
            @Valid @RequestBody VendorRequest request) {
        return vendorService.update(actor != null ? actor.id() : null, id, request);
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasAnyRole('FINANCE','ADMIN')")
    public VendorResponse deactivate(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id) {
        return vendorService.deactivate(actor != null ? actor.id() : null, id);
    }

    @PatchMapping("/{id}/reactivate")
    @PreAuthorize("hasAnyRole('FINANCE','ADMIN')")
    public VendorResponse reactivate(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable UUID id) {
        return vendorService.reactivate(actor != null ? actor.id() : null, id);
    }
}
