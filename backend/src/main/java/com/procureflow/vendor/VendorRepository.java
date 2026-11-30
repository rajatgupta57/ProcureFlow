package com.procureflow.vendor;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendorRepository extends JpaRepository<Vendor, UUID> {
    List<Vendor> findAllByIsActiveTrueOrderByCompanyNameAsc();
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);
    boolean existsByGstinIgnoreCase(String gstin);
    boolean existsByGstinIgnoreCaseAndIdNot(String gstin, UUID id);
    long countByIsActiveTrue();
    long countByIsActiveFalse();
}
