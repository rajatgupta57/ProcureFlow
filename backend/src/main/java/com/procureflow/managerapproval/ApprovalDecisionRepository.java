package com.procureflow.managerapproval;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, UUID> {
    Page<ApprovalDecision> findAllByManager_Id(UUID managerId, Pageable pageable);
}
