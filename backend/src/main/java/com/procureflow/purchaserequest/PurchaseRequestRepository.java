package com.procureflow.purchaserequest;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;

public interface PurchaseRequestRepository extends JpaRepository<PurchaseRequest, UUID> {
    Page<PurchaseRequest> findAllByRequestedBy_Id(UUID requestedById, Pageable pageable);
    Optional<PurchaseRequest> findByIdAndRequestedBy_Id(UUID id, UUID requestedById);

    Page<PurchaseRequest> findAllByAssignedManager_IdAndStatus(UUID managerId,
            PurchaseRequestStatus status, Pageable pageable);
    Optional<PurchaseRequest> findByIdAndAssignedManager_Id(UUID id, UUID managerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from PurchaseRequest request where request.id = :id")
    Optional<PurchaseRequest> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "SELECT nextval('purchase_request_number_seq')", nativeQuery = true)
    long nextRequestNumber();
}
