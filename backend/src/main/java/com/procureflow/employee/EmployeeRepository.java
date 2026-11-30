package com.procureflow.employee;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {
    List<Employee> findAllByRoleAndActiveTrueOrderByFullNameAsc(EmployeeRole role);
    Optional<Employee> findByIdAndRoleAndActiveTrue(UUID id, EmployeeRole role);
    Optional<Employee> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);
    boolean existsByIdAndRoleAndActiveTrue(UUID id, EmployeeRole role);
}
