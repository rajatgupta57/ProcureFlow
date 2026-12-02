package com.procureflow.vendor;

import com.procureflow.vendor.dto.VendorRequest;
import com.procureflow.vendor.dto.VendorResponse;
import com.procureflow.vendor.dto.VendorSummaryResponse;
import com.procureflow.vendor.exception.DuplicateVendorException;
import com.procureflow.vendor.exception.VendorNotFoundException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VendorService {
    private final VendorRepository vendorRepository;

    public VendorService(VendorRepository vendorRepository) {
        this.vendorRepository = vendorRepository;
    }

    @Transactional
    public VendorResponse create(VendorRequest request) {
        NormalizedVendor data = normalize(request);
        ensureUnique(data, null);
        Vendor vendor = new Vendor(UUID.randomUUID(), data.companyName(), data.contactPerson(), data.email(),
                data.phone(), data.gstin(), data.address(), data.city(), data.state(), data.pincode());
        return save(vendor);
    }

    public List<VendorResponse> listActive() {
        return vendorRepository.findAllByIsActiveTrueOrderByCompanyNameAsc().stream()
                .map(VendorResponse::from).toList();
    }

    public List<VendorSummaryResponse> listActiveSummaries() {
        return vendorRepository.findAllByIsActiveTrueOrderByCompanyNameAsc().stream()
                .map(VendorSummaryResponse::from).toList();
    }

    public VendorResponse getById(UUID id) {
        return VendorResponse.from(findVendor(id));
    }

    @Transactional
    public VendorResponse update(UUID id, VendorRequest request) {
        Vendor vendor = findVendor(id);
        NormalizedVendor data = normalize(request);
        ensureUnique(data, id);
        vendor.updateDetails(data.companyName(), data.contactPerson(), data.email(), data.phone(),
                data.gstin(), data.address(), data.city(), data.state(), data.pincode());
        return save(vendor);
    }

    @Transactional
    public VendorResponse deactivate(UUID id) {
        Vendor vendor = findVendor(id);
        vendor.deactivate();
        return VendorResponse.from(vendorRepository.save(vendor));
    }

    private Vendor findVendor(UUID id) {
        return vendorRepository.findById(id).orElseThrow(() -> new VendorNotFoundException(id));
    }

    private void ensureUnique(NormalizedVendor data, UUID excludedId) {
        boolean emailExists = excludedId == null
                ? vendorRepository.existsByEmailIgnoreCase(data.email())
                : vendorRepository.existsByEmailIgnoreCaseAndIdNot(data.email(), excludedId);
        if (emailExists) throw new DuplicateVendorException("email");

        if (data.gstin() != null) {
            boolean gstinExists = excludedId == null
                    ? vendorRepository.existsByGstinIgnoreCase(data.gstin())
                    : vendorRepository.existsByGstinIgnoreCaseAndIdNot(data.gstin(), excludedId);
            if (gstinExists) throw new DuplicateVendorException("GSTIN");
        }
    }

    private VendorResponse save(Vendor vendor) {
        try {
            return VendorResponse.from(vendorRepository.saveAndFlush(vendor));
        } catch (DataIntegrityViolationException exception) {
            String message = exception.getMostSpecificCause().getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains("gstin")) {
                throw new DuplicateVendorException("GSTIN");
            }
            if (message != null && message.toLowerCase(Locale.ROOT).contains("email")) {
                throw new DuplicateVendorException("email");
            }
            throw exception;
        }
    }

    private NormalizedVendor normalize(VendorRequest request) {
        return new NormalizedVendor(request.companyName().trim(), clean(request.contactPerson()),
                request.email().trim().toLowerCase(Locale.ROOT), clean(request.phone()),
                clean(request.gstin()) == null ? null : clean(request.gstin()).toUpperCase(Locale.ROOT),
                clean(request.address()), clean(request.city()), clean(request.state()), clean(request.pincode()));
    }

    private String clean(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private record NormalizedVendor(String companyName, String contactPerson, String email, String phone,
                                    String gstin, String address, String city, String state, String pincode) { }
}
