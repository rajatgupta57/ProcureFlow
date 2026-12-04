package com.procureflow.vendor;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface VendorRepository extends JpaRepository<Vendor, UUID>, JpaSpecificationExecutor<Vendor> {
    List<Vendor> findAllByIsActiveTrueOrderByCompanyNameAsc();
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);
    boolean existsByGstinIgnoreCase(String gstin);
    boolean existsByGstinIgnoreCaseAndIdNot(String gstin, UUID id);
    long countByIsActiveTrue();
    long countByIsActiveFalse();
}
