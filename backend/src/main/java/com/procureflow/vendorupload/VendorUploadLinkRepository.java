package com.procureflow.vendorupload;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendorUploadLinkRepository extends JpaRepository<VendorUploadLink, UUID> {
    Optional<VendorUploadLink> findFirstByPurchaseOrderIdAndStatusOrderByCreatedAtDesc(UUID poId, String status);
    Optional<VendorUploadLink> findByTokenHash(String hash);
}
