package com.procureflow.employee;

import com.procureflow.employee.dto.EmployeeRequest;
import com.procureflow.employee.dto.EmployeeResponse;
import com.procureflow.employee.dto.EmployeeUpdateRequest;
import com.procureflow.employee.dto.UserPageResponse;
import com.procureflow.employee.dto.UserProvisionRequest;
import com.procureflow.employee.dto.UserResponse;
import com.procureflow.employee.exception.DuplicateEmployeeException;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.employee.exception.InvalidManagerException;
import com.procureflow.employee.exception.InvalidUserQueryException;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EmployeeService {
    private final EmployeeRepository employeeRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    public EmployeeService(EmployeeRepository employeeRepository, BCryptPasswordEncoder passwordEncoder) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public EmployeeResponse create(EmployeeRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email, null);
        validateManager(request.managerId());
        Employee employee = new Employee(UUID.randomUUID(), request.fullName().trim(), email,
                passwordEncoder.encode(request.password()), request.managerId());
        return save(employee);
    }

    public List<EmployeeResponse> listActive() {
        return employeeRepository.findAllByRoleAndActiveTrueOrderByFullNameAsc(EmployeeRole.EMPLOYEE)
                .stream().map(EmployeeResponse::from).toList();
    }

    public EmployeeResponse getById(UUID id) {
        return EmployeeResponse.from(findEmployee(id));
    }

    @Transactional
    public EmployeeResponse update(UUID id, EmployeeUpdateRequest request) {
        Employee employee = findEmployee(id);
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email, id);
        validateManager(request.managerId());
        employee.updateDetails(request.fullName().trim(), email, request.managerId());
        return save(employee);
    }

    public UserPageResponse listUsers(EmployeeRole role, Boolean active, String search, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidUserQueryException("Page must be >= 0 and size must be between 1 and 100");
        }
        String normalizedSearch = search == null || search.isBlank()
                ? null
                : search.trim().toLowerCase(Locale.ROOT);
        Specification<Employee> specification = (root, query, criteria) -> {
            var predicates = new ArrayList<Predicate>();
            if (role != null) {
                predicates.add(criteria.equal(root.get("role"), role));
            }
            if (active != null) {
                predicates.add(criteria.equal(root.get("active"), active));
            }
            if (normalizedSearch != null) {
                String escaped = normalizedSearch
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");
                String pattern = "%" + escaped + "%";
                predicates.add(criteria.or(
                        criteria.like(criteria.lower(root.get("fullName")), pattern, '\\'),
                        criteria.like(criteria.lower(root.get("email")), pattern, '\\')));
            }
            return criteria.and(predicates.toArray(Predicate[]::new));
        };
        var result = employeeRepository.findAll(specification, PageRequest.of(
                page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
        return new UserPageResponse(
                result.getContent().stream().map(UserResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast());
    }

    public UserResponse getUserById(UUID id) {
        Employee user = employeeRepository.findById(id)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse provisionUser(UserProvisionRequest request) {
        if (request.role() == null) {
            throw new IllegalArgumentException("role must not be null");
        }
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email, null);
        validateManager(request.managerId());
        Employee user = new Employee(UUID.randomUUID(), request.fullName().trim(), email,
                passwordEncoder.encode(request.password()), request.role(), request.managerId());
        return UserResponse.from(persist(user));
    }

    @Transactional
    public UserResponse updateRole(UUID id, EmployeeRole role) {
        if (role == null) {
            throw new IllegalArgumentException("role must not be null");
        }
        Employee user = employeeRepository.findById(id)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
        user.changeRole(role);
        return UserResponse.from(persist(user));
    }

    @Transactional
    public EmployeeResponse deactivate(UUID id) {
        Employee employee = findEmployee(id);
        employee.deactivate();
        return EmployeeResponse.from(employeeRepository.save(employee));
    }

    private Employee findEmployee(UUID id) {
        return employeeRepository.findById(id)
                .filter(employee -> employee.getRole() == EmployeeRole.EMPLOYEE)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
    }

    private void validateManager(UUID managerId) {
        if (managerId != null && !employeeRepository.existsByIdAndRoleAndActiveTrue(managerId, EmployeeRole.MANAGER)) {
            throw new InvalidManagerException(managerId);
        }
    }

    private void ensureEmailAvailable(String email, UUID excludedId) {
        boolean exists = excludedId == null ? employeeRepository.existsByEmailIgnoreCase(email)
                : employeeRepository.existsByEmailIgnoreCaseAndIdNot(email, excludedId);
        if (exists) throw new DuplicateEmployeeException();
    }

    private EmployeeResponse save(Employee employee) {
        return EmployeeResponse.from(persist(employee));
    }

    private Employee persist(Employee employee) {
        try {
            return employeeRepository.saveAndFlush(employee);
        } catch (DataIntegrityViolationException exception) {
            // Keep database error details private; they may contain bound values.
            throw new DuplicateEmployeeException();
        }
    }

    private String normalizeEmail(String email) { return email.trim().toLowerCase(Locale.ROOT); }
}
