package com.procureflow.invoice.processing;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceDiscrepancyRepository extends JpaRepository<InvoiceDiscrepancy, UUID> {
    List<InvoiceDiscrepancy> findByInvoiceIdOrderByCreatedAt(UUID invoiceId);

    boolean existsByInvoiceIdAndStatus(UUID invoiceId, String status);

    void deleteByInvoiceIdAndStatus(UUID invoiceId, String status);
}
