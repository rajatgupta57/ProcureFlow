package com.procureflow.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id=:id")
    java.util.Optional<Payment> findByIdForUpdate(@Param("id") UUID id);
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.invoice.id=:id and p.status='RECORDED'")
    BigDecimal totalRecorded(@Param("id") UUID invoiceId);
    @Query("select p from Payment p where p.invoice.id=:id order by p.createdAt desc")
    List<Payment> history(@Param("id") UUID invoiceId);
    @Query("select p from Payment p where (:invoiceId is null or p.invoice.id=:invoiceId) and (:vendorId is null or p.invoice.vendor.id=:vendorId) and (:status is null or p.status=:status) and (:fromDate is null or p.paymentDate>=:fromDate) and (:toDate is null or p.paymentDate<=:toDate)")
    Page<Payment> search(@Param("invoiceId") UUID invoiceId, @Param("vendorId") UUID vendorId,
            @Param("status") PaymentStatus status, @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate, Pageable pageable);
}
