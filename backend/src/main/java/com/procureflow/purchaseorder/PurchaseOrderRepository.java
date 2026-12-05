package com.procureflow.purchaseorder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select po from PurchaseOrder po where po.id = :id")
    Optional<PurchaseOrder> findByIdForUpdate(@Param("id") UUID id);
    Optional<PurchaseOrder> findByPoNumber(String poNumber);
    boolean existsByPurchaseRequest_Id(UUID purchaseRequestId);
    boolean existsByPurchaseRequest_IdAndStatusNot(UUID purchaseRequestId, PurchaseOrderStatus status);
    List<PurchaseOrder> findAllByPurchaseRequest_IdOrderByCreatedAtDesc(UUID purchaseRequestId);
    Optional<PurchaseOrder> findFirstByReplacesPurchaseOrder_IdOrderByCreatedAtDesc(UUID replacedPurchaseOrderId);
    boolean existsByReplacesPurchaseOrder_Id(UUID replacedPurchaseOrderId);

    @EntityGraph(attributePaths = {"vendor", "purchaseRequest", "replacesPurchaseOrder"})
    @Query("select distinct po from PurchaseOrder po where "
            + "(:status is null or po.status = :status) and "
            + "(:vendorId is null or po.vendor.id = :vendorId) and "
            + "(:requestId is null or po.purchaseRequest.id = :requestId)")
    Page<PurchaseOrder> search(@Param("status") PurchaseOrderStatus status,
            @Param("vendorId") UUID vendorId, @Param("requestId") UUID requestId, Pageable pageable);

    @Query(value = "SELECT nextval('purchase_order_number_seq')", nativeQuery = true)
    long nextPurchaseOrderNumber();

    @Query("select po.status, count(po) from PurchaseOrder po where po.createdAt >= :from and po.createdAt < :to group by po.status")
    List<Object[]> countGroupedByStatus(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select coalesce(sum(po.totalAmount), 0) from PurchaseOrder po where po.status <> com.procureflow.purchaseorder.PurchaseOrderStatus.CANCELLED and po.createdAt >= :from and po.createdAt < :to")
    BigDecimal sumOrderedAmountExcludingCancelled(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select po.vendor.id, po.vendor.companyName, count(po), coalesce(sum(po.totalAmount), 0) from PurchaseOrder po where po.status <> com.procureflow.purchaseorder.PurchaseOrderStatus.CANCELLED and po.createdAt >= :from and po.createdAt < :to group by po.vendor.id, po.vendor.companyName order by coalesce(sum(po.totalAmount), 0) desc")
    List<Object[]> summarizeSpendByVendor(@Param("from") Instant from, @Param("to") Instant to, Pageable pageable);
}
