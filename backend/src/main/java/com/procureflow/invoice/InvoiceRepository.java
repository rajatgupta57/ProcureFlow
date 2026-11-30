package com.procureflow.invoice;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    java.util.Optional<Invoice> findByIdForUpdate(@Param("id") UUID id);
    @Query("select sum(i.invoiceAmount) from Invoice i where i.purchaseOrder.id = :poId")
    java.math.BigDecimal sumInvoiceAmountsForPo(@Param("poId") UUID poId);
    boolean existsByVendor_IdAndInvoiceNumber(UUID vendorId, String invoiceNumber);
    @Query("select i from Invoice i where (:poId is null or i.purchaseOrder.id = :poId) "
            + "and (:vendorId is null or i.vendor.id = :vendorId) "
            + "and (:status is null or i.status = :status)")
    Page<Invoice> search(@Param("poId") UUID poId, @Param("vendorId") UUID vendorId,
            @Param("status") InvoiceStatus status, Pageable pageable);
}
