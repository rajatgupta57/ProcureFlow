package com.procureflow.purchaserequest;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PurchaseRequestRepository extends JpaRepository<PurchaseRequest, UUID> {
    Page<PurchaseRequest> findAllByRequestedBy_Id(UUID requestedById, Pageable pageable);
    Optional<PurchaseRequest> findByIdAndRequestedBy_Id(UUID id, UUID requestedById);

    @Query(value = "SELECT nextval('purchase_request_number_seq')", nativeQuery = true)
    long nextRequestNumber();
}
