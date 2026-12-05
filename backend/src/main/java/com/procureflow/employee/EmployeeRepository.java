package com.procureflow.employee;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface EmployeeRepository extends JpaRepository<Employee, UUID>, JpaSpecificationExecutor<Employee> {
    List<Employee> findAllByRoleAndActiveTrueOrderByFullNameAsc(EmployeeRole role);
    Optional<Employee> findByIdAndRoleAndActiveTrue(UUID id, EmployeeRole role);
    Optional<Employee> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);
    boolean existsByIdAndRoleAndActiveTrue(UUID id, EmployeeRole role);
    boolean existsByIdAndRoleInAndActiveTrue(UUID id, java.util.Collection<EmployeeRole> roles);
    boolean existsByManagerIdAndActiveTrue(UUID managerId);
    List<Employee> findAllByOrderByFullNameAsc();

    @Query("select e.role, count(e) from Employee e group by e.role")
    List<Object[]> countGroupedByRole();
    long countByActiveTrue();
    long countByActiveFalse();
}
