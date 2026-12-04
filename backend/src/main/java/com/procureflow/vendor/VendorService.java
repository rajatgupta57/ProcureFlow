package com.procureflow.vendor;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.vendor.dto.VendorPageResponse;
import com.procureflow.vendor.dto.VendorRequest;
import com.procureflow.vendor.dto.VendorResponse;
import com.procureflow.vendor.dto.VendorSummaryResponse;
import com.procureflow.vendor.exception.DuplicateVendorException;
import com.procureflow.vendor.exception.InvalidVendorQueryException;
import com.procureflow.vendor.exception.VendorNotFoundException;
import com.procureflow.vendor.exception.VendorStateException;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VendorService {
    private static final UUID SYSTEM_ACTOR = new UUID(0L, 0L);

    private final VendorRepository vendorRepository;
    private final AuditService audit;

    public VendorService(VendorRepository vendorRepository) {
        this(vendorRepository, null);
    }

    @Autowired
    public VendorService(VendorRepository vendorRepository, AuditService audit) {
        this.vendorRepository = vendorRepository;
        this.audit = audit;
    }

    @Transactional
    public VendorResponse create(VendorRequest request) {
        return create(null, request);
    }

    @Transactional
    public VendorResponse create(UUID actorId, VendorRequest request) {
        NormalizedVendor data = normalize(request);
        ensureUnique(data, null);
        Vendor vendor = new Vendor(UUID.randomUUID(), data.companyName(), data.contactPerson(), data.email(),
                data.phone(), data.gstin(), data.address(), data.city(), data.state(), data.pincode());
        Vendor saved = persist(vendor);
        Map<String, Object> details = new HashMap<>();
        details.put("companyName", saved.getCompanyName());
        details.put("email", saved.getEmail());
        details.put("gstin", saved.getGstin());
        details.put("isActive", saved.isActive());
        recordAudit(actorId, AuditAction.VENDOR_CREATED, saved.getId(), details);
        return VendorResponse.from(saved);
    }

    public List<VendorResponse> listActive() {
        return vendorRepository.findAllByIsActiveTrueOrderByCompanyNameAsc().stream()
                .map(VendorResponse::from).toList();
    }

    public List<VendorResponse> list(Boolean active, String search) {
        Specification<Vendor> specification = buildSpecification(active, search);
        return vendorRepository.findAll(specification, Sort.by(Sort.Direction.ASC, "companyName"))
                .stream()
                .map(VendorResponse::from)
                .toList();
    }

    public VendorPageResponse searchPaged(Boolean active, String search, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidVendorQueryException("Page must be >= 0 and size must be between 1 and 100");
        }
        Page<Vendor> result = vendorRepository.findAll(
                buildSpecification(active, search),
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "companyName")
                        .and(Sort.by(Sort.Direction.ASC, "id"))));
        return new VendorPageResponse(
                result.getContent().stream().map(VendorResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast());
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
        return update(null, id, request);
    }

    @Transactional
    public VendorResponse update(UUID actorId, UUID id, VendorRequest request) {
        Vendor vendor = findVendor(id);
        NormalizedVendor data = normalize(request);
        ensureUnique(data, id);

        String previousCompanyName = vendor.getCompanyName();
        String previousEmail = vendor.getEmail();
        String previousGstin = vendor.getGstin();

        vendor.updateDetails(data.companyName(), data.contactPerson(), data.email(), data.phone(),
                data.gstin(), data.address(), data.city(), data.state(), data.pincode());
        Vendor saved = persist(vendor);

        Map<String, Object> details = new HashMap<>();
        details.put("previousCompanyName", previousCompanyName);
        details.put("newCompanyName", saved.getCompanyName());
        details.put("previousEmail", previousEmail);
        details.put("newEmail", saved.getEmail());
        details.put("previousGstin", previousGstin);
        details.put("newGstin", saved.getGstin());
        recordAudit(actorId, AuditAction.VENDOR_UPDATED, saved.getId(), details);
        return VendorResponse.from(saved);
    }

    @Transactional
    public VendorResponse deactivate(UUID id) {
        return deactivate(null, id);
    }

    @Transactional
    public VendorResponse deactivate(UUID actorId, UUID id) {
        Vendor vendor = findVendor(id);
        if (!vendor.isActive()) {
            throw new VendorStateException("Vendor is already inactive");
        }
        vendor.deactivate();
        Vendor saved = vendorRepository.save(vendor);
        recordAudit(actorId, AuditAction.VENDOR_DEACTIVATED, saved.getId(), Map.of(
                "companyName", saved.getCompanyName(),
                "previousActive", true,
                "newActive", false));
        return VendorResponse.from(saved);
    }

    @Transactional
    public VendorResponse reactivate(UUID actorId, UUID id) {
        Vendor vendor = findVendor(id);
        if (vendor.isActive()) {
            throw new VendorStateException("Vendor is already active");
        }
        vendor.activate();
        Vendor saved = vendorRepository.save(vendor);
        recordAudit(actorId, AuditAction.VENDOR_REACTIVATED, saved.getId(), Map.of(
                "companyName", saved.getCompanyName(),
                "previousActive", false,
                "newActive", true));
        return VendorResponse.from(saved);
    }

    private Specification<Vendor> buildSpecification(Boolean active, String search) {
        String normalizedSearch = search == null || search.isBlank()
                ? null
                : search.trim().toLowerCase(Locale.ROOT);
        return (root, query, criteria) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (active != null) {
                predicates.add(criteria.equal(root.get("isActive"), active));
            }
            if (normalizedSearch != null) {
                String escaped = normalizedSearch
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");
                String pattern = "%" + escaped + "%";
                predicates.add(criteria.or(
                        criteria.like(criteria.lower(root.get("companyName")), pattern, '\\'),
                        criteria.like(criteria.lower(root.get("email")), pattern, '\\'),
                        criteria.like(criteria.lower(root.get("gstin")), pattern, '\\'),
                        criteria.like(criteria.lower(root.get("city")), pattern, '\\'),
                        criteria.like(criteria.lower(root.get("state")), pattern, '\\')));
            }
            return criteria.and(predicates.toArray(Predicate[]::new));
        };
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

    private Vendor persist(Vendor vendor) {
        try {
            return vendorRepository.saveAndFlush(vendor);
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

    private void recordAudit(UUID actorId, AuditAction action, UUID vendorId, Map<String, Object> details) {
        if (audit != null) {
            audit.record(actorId != null ? actorId : SYSTEM_ACTOR, action, "VENDOR", vendorId, details);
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
