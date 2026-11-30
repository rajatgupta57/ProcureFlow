package com.procureflow.managerapproval;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, UUID> {
    Page<ApprovalDecision> findAllByManager_Id(UUID managerId, Pageable pageable);

    @Query("select d.decision, count(d) from ApprovalDecision d where d.manager.id = :managerId and d.decidedAt >= :from and d.decidedAt < :to group by d.decision")
    List<Object[]> countByManagerGroupedByDecision(@Param("managerId") UUID managerId, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select d from ApprovalDecision d join fetch d.purchaseRequest where d.manager.id = :managerId and d.decidedAt >= :from and d.decidedAt < :to order by d.decidedAt desc, d.id desc")
    List<ApprovalDecision> findRecentByManager(@Param("managerId") UUID managerId, @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);
}
