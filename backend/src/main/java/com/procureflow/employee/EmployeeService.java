package com.procureflow.employee;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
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
import com.procureflow.employee.exception.InvalidUserStateException;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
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
    private static final UUID SYSTEM_ACTOR = new UUID(0L, 0L);

    private final EmployeeRepository employeeRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuditService audit;

    public EmployeeService(EmployeeRepository employeeRepository, BCryptPasswordEncoder passwordEncoder) {
        this(employeeRepository, passwordEncoder, null);
    }

    @Autowired
    public EmployeeService(
            EmployeeRepository employeeRepository,
            BCryptPasswordEncoder passwordEncoder,
            AuditService audit) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    @Transactional
    public EmployeeResponse create(EmployeeRequest request) {
        return create(null, request);
    }

    @Transactional
    public EmployeeResponse create(UUID actorId, EmployeeRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email, null);
        validateManager(null, request.managerId());
        Employee employee = new Employee(UUID.randomUUID(), request.fullName().trim(), email,
                passwordEncoder.encode(request.password()), request.managerId());
        Employee saved = persist(employee);
        recordUserCreated(actorId, saved);
        return EmployeeResponse.from(saved);
    }

    public List<EmployeeResponse> listActive() {
        return employeeRepository.findAllByRoleAndActiveTrueOrderByFullNameAsc(EmployeeRole.EMPLOYEE)
                .stream().map(EmployeeResponse::from).toList();
    }

    public List<UserResponse> listActiveManagers() {
        return employeeRepository.findAllByRoleAndActiveTrueOrderByFullNameAsc(EmployeeRole.MANAGER)
                .stream().map(UserResponse::from).toList();
    }

    public EmployeeResponse getById(UUID id) {
        return EmployeeResponse.from(findEmployee(id));
    }

    @Transactional
    public EmployeeResponse update(UUID id, EmployeeUpdateRequest request) {
        return update(null, id, request);
    }

    @Transactional
    public EmployeeResponse update(UUID actorId, UUID id, EmployeeUpdateRequest request) {
        Employee employee = findEmployee(id);
        return EmployeeResponse.from(updateProfileInternal(actorId, employee, request));
    }

    @Transactional
    public UserResponse updateUser(UUID actorId, UUID id, EmployeeUpdateRequest request) {
        Employee user = employeeRepository.findById(id)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
        return UserResponse.from(updateProfileInternal(actorId, user, request));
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
        return provisionUser(null, request);
    }

    @Transactional
    public UserResponse provisionUser(UUID actorId, UserProvisionRequest request) {
        if (request.role() == null) {
            throw new IllegalArgumentException("role must not be null");
        }
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email, null);
        validateManager(null, request.managerId());
        Employee user = new Employee(UUID.randomUUID(), request.fullName().trim(), email,
                passwordEncoder.encode(request.password()), request.role(), request.managerId());
        Employee saved = persist(user);
        recordUserCreated(actorId, saved);
        return UserResponse.from(saved);
    }

    @Transactional
    public UserResponse updateRole(UUID id, EmployeeRole role) {
        return updateRole(null, id, role);
    }

    @Transactional
    public UserResponse updateRole(UUID actorId, UUID id, EmployeeRole role) {
        if (role == null) {
            throw new IllegalArgumentException("role must not be null");
        }
        if (actorId != null && actorId.equals(id)) {
            throw new InvalidUserStateException("Administrators cannot modify their own role");
        }
        Employee user = employeeRepository.findById(id)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
        EmployeeRole previousRole = user.getRole();
        if (previousRole == EmployeeRole.MANAGER
                && role != EmployeeRole.MANAGER
                && employeeRepository.existsByManagerIdAndActiveTrue(id)) {
            throw new InvalidUserStateException(
                    "Cannot change role of a manager with active direct reports");
        }
        user.changeRole(role);
        Employee saved = persist(user);
        recordAudit(actorId, AuditAction.USER_ROLE_CHANGED, saved.getId(), Map.of(
                "email", saved.getEmail(),
                "previousRole", previousRole.name(),
                "newRole", saved.getRole().name()));
        return UserResponse.from(saved);
    }

    @Transactional
    public EmployeeResponse deactivate(UUID id) {
        return deactivate(null, id);
    }

    @Transactional
    public EmployeeResponse deactivate(UUID actorId, UUID id) {
        Employee employee = findEmployee(id);
        return EmployeeResponse.from(deactivateInternal(actorId, employee));
    }

    @Transactional
    public UserResponse deactivateUser(UUID actorId, UUID id) {
        Employee user = employeeRepository.findById(id)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
        return UserResponse.from(deactivateInternal(actorId, user));
    }

    @Transactional
    public UserResponse reactivateUser(UUID actorId, UUID id) {
        Employee user = employeeRepository.findById(id)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
        if (user.isActive()) {
            throw new InvalidUserStateException("User account is already active");
        }
        user.activate();
        Employee saved = persist(user);
        recordAudit(actorId, AuditAction.USER_REACTIVATED, saved.getId(), Map.of(
                "email", saved.getEmail(),
                "role", saved.getRole().name(),
                "previousActive", false,
                "newActive", true));
        return UserResponse.from(saved);
    }

    private Employee updateProfileInternal(UUID actorId, Employee user, EmployeeUpdateRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email, user.getId());
        validateManager(user.getId(), request.managerId());

        String previousFullName = user.getFullName();
        String previousEmail = user.getEmail();
        UUID previousManagerId = user.getManagerId();

        user.updateDetails(request.fullName().trim(), email, request.managerId());
        Employee saved = persist(user);

        Map<String, Object> details = new HashMap<>();
        details.put("role", saved.getRole().name());
        details.put("previousFullName", previousFullName);
        details.put("newFullName", saved.getFullName());
        details.put("previousEmail", previousEmail);
        details.put("newEmail", saved.getEmail());
        details.put("previousManagerId", previousManagerId == null ? null : previousManagerId.toString());
        details.put("newManagerId", saved.getManagerId() == null ? null : saved.getManagerId().toString());
        recordAudit(actorId, AuditAction.USER_UPDATED, saved.getId(), details);
        return saved;
    }

    private Employee deactivateInternal(UUID actorId, Employee user) {
        if (actorId != null && actorId.equals(user.getId())) {
            throw new InvalidUserStateException("Administrators cannot deactivate their own account");
        }
        if (!user.isActive()) {
            throw new InvalidUserStateException("User account is already inactive");
        }
        user.deactivate();
        Employee saved = employeeRepository.save(user);
        recordAudit(actorId, AuditAction.USER_DEACTIVATED, saved.getId(), Map.of(
                "email", saved.getEmail(),
                "role", saved.getRole().name(),
                "previousActive", true,
                "newActive", false));
        return saved;
    }

    private Employee findEmployee(UUID id) {
        return employeeRepository.findById(id)
                .filter(employee -> employee.getRole() == EmployeeRole.EMPLOYEE)
                .orElseThrow(() -> new EmployeeNotFoundException(id));
    }

    private void validateManager(UUID targetUserId, UUID managerId) {
        if (managerId == null) {
            return;
        }
        if (targetUserId != null && targetUserId.equals(managerId)) {
            throw new InvalidManagerException("A user cannot be assigned as their own manager");
        }
        Employee manager = employeeRepository.findByIdAndRoleAndActiveTrue(managerId, EmployeeRole.MANAGER)
                .orElseThrow(() -> new InvalidManagerException(managerId));

        Set<UUID> visited = new HashSet<>();
        if (targetUserId != null) {
            visited.add(targetUserId);
        }
        visited.add(manager.getId());

        UUID ancestorId = manager.getManagerId();
        while (ancestorId != null) {
            if (!visited.add(ancestorId)) {
                throw new InvalidManagerException("Circular manager hierarchy is not permitted");
            }
            ancestorId = employeeRepository.findById(ancestorId)
                    .map(Employee::getManagerId)
                    .orElse(null);
        }
    }

    private void ensureEmailAvailable(String email, UUID excludedId) {
        boolean exists = excludedId == null ? employeeRepository.existsByEmailIgnoreCase(email)
                : employeeRepository.existsByEmailIgnoreCaseAndIdNot(email, excludedId);
        if (exists) throw new DuplicateEmployeeException();
    }

    private Employee persist(Employee employee) {
        try {
            return employeeRepository.saveAndFlush(employee);
        } catch (DataIntegrityViolationException exception) {
            // Keep database error details private; they may contain bound values.
            throw new DuplicateEmployeeException();
        }
    }

    private void recordUserCreated(UUID actorId, Employee saved) {
        Map<String, Object> details = new HashMap<>();
        details.put("fullName", saved.getFullName());
        details.put("email", saved.getEmail());
        details.put("role", saved.getRole().name());
        details.put("managerId", saved.getManagerId() == null ? null : saved.getManagerId().toString());
        recordAudit(actorId, AuditAction.USER_CREATED, saved.getId(), details);
    }

    private void recordAudit(UUID actorId, AuditAction action, UUID targetUserId, Map<String, Object> details) {
        if (audit != null) {
            audit.record(actorId != null ? actorId : SYSTEM_ACTOR, action, "USER", targetUserId, details);
        }
    }

    private String normalizeEmail(String email) { return email.trim().toLowerCase(Locale.ROOT); }
}
