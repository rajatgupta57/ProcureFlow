package com.procureflow.purchaserequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;

public interface PurchaseRequestRepository extends JpaRepository<PurchaseRequest, UUID> {
    @EntityGraph(attributePaths = {"requestedBy", "assignedManager", "vendor"})
    Page<PurchaseRequest> findAllByRequestedBy_Id(UUID requestedById, Pageable pageable);
    Optional<PurchaseRequest> findByIdAndRequestedBy_Id(UUID id, UUID requestedById);

    @EntityGraph(attributePaths = {"requestedBy", "assignedManager", "vendor"})
    Page<PurchaseRequest> findAllByAssignedManager_IdAndStatus(UUID managerId,
            PurchaseRequestStatus status, Pageable pageable);
    Optional<PurchaseRequest> findByIdAndAssignedManager_Id(UUID id, UUID managerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from PurchaseRequest request where request.id = :id")
    Optional<PurchaseRequest> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "SELECT nextval('purchase_request_number_seq')", nativeQuery = true)
    long nextRequestNumber();

    @Query("select pr.status, count(pr) from PurchaseRequest pr where pr.requestedBy.id = :employeeId and pr.createdAt >= :from and pr.createdAt < :to group by pr.status")
    List<Object[]> countByRequestedByGroupedByStatus(@Param("employeeId") UUID employeeId, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select coalesce(sum(pr.estimatedAmount), 0) from PurchaseRequest pr where pr.requestedBy.id = :employeeId and pr.createdAt >= :from and pr.createdAt < :to")
    BigDecimal sumEstimatedAmountByRequestedBy(@Param("employeeId") UUID employeeId, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select pr from PurchaseRequest pr join fetch pr.vendor where pr.requestedBy.id = :employeeId and pr.createdAt >= :from and pr.createdAt < :to order by pr.createdAt desc, pr.id desc")
    List<PurchaseRequest> findRecentByRequestedBy(@Param("employeeId") UUID employeeId, @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("select count(pr) from PurchaseRequest pr where pr.assignedManager.id = :managerId and pr.status = :status and pr.createdAt >= :from and pr.createdAt < :to")
    long countByAssignedManagerAndStatus(@Param("managerId") UUID managerId, @Param("status") PurchaseRequestStatus status, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select pr from PurchaseRequest pr join fetch pr.requestedBy join fetch pr.vendor where pr.assignedManager.id = :managerId and pr.status = :status and pr.createdAt >= :from and pr.createdAt < :to order by pr.createdAt desc, pr.id desc")
    List<PurchaseRequest> findRecentByAssignedManagerAndStatus(@Param("managerId") UUID managerId, @Param("status") PurchaseRequestStatus status, @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @EntityGraph(attributePaths = {"requestedBy", "assignedManager", "vendor"})
    @Query("select pr from PurchaseRequest pr where (:status is null or pr.status = :status) "
            + "and (:vendorId is null or pr.vendor.id = :vendorId) "
            + "and (:unconvertedOnly = false or not exists ("
            + "select 1 from PurchaseOrder po where po.purchaseRequest.id = pr.id "
            + "and po.status <> com.procureflow.purchaseorder.PurchaseOrderStatus.CANCELLED))")
    Page<PurchaseRequest> searchForProcurement(
            @Param("status") PurchaseRequestStatus status,
            @Param("vendorId") UUID vendorId,
            @Param("unconvertedOnly") boolean unconvertedOnly,
            Pageable pageable);

    @Query("select pr.status, count(pr) from PurchaseRequest pr where pr.createdAt >= :from and pr.createdAt < :to group by pr.status")
    List<Object[]> countGroupedByStatus(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select coalesce(sum(pr.estimatedAmount), 0) from PurchaseRequest pr where pr.createdAt >= :from and pr.createdAt < :to")
    BigDecimal sumEstimatedAmount(@Param("from") Instant from, @Param("to") Instant to);
}
