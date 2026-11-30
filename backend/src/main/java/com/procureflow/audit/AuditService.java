package com.procureflow.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.audit.dto.AuditEventPageResponse;
import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import java.time.Instant;
import java.util.Map;
import java.util.ArrayList;
import jakarta.persistence.criteria.Predicate;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final AuditEventRepository events;
    private final EmployeeRepository employees;
    private final ObjectMapper mapper;
    public AuditService(AuditEventRepository events, EmployeeRepository employees) {
        this.events=events; this.employees=employees; this.mapper=new ObjectMapper().findAndRegisterModules();
    }
    @Transactional
    public void record(UUID actor, AuditAction action, String entityType, UUID entityId, Map<String, ?> details) {
        try {
            String safeDetails = mapper.writeValueAsString(details)
                    .replaceAll("(?i)(password|api[_-]?key|secret|authorization|upload[_-]?token)(\\s*:\\s*)\\\"?[^,}\\\"]+", "$1$2\\\"[REDACTED]\\\"")
                    .replaceAll("\\\"eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\\"", "\"[REDACTED]\"");
            events.saveAndFlush(new AuditEvent(UUID.randomUUID(),actor,action.name(),entityType,entityId,Instant.now(),safeDetails));
        }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not serialize audit details", ex); }
    }
    @Transactional(readOnly=true)
    public AuditEventPageResponse search(UUID requester, UUID actor, String action, String entityType,
            UUID entityId, Instant from, Instant to, int page, int size) {
        if (!employees.existsByIdAndRoleAndActiveTrue(requester, EmployeeRole.AUDITOR)
                && !employees.existsByIdAndRoleAndActiveTrue(requester, EmployeeRole.ADMIN)) {
            throw new AuditAccessException();
        }
        if(page<0||size<1||size>100) throw new AuditQueryException("Page must be >= 0 and size must be between 1 and 100");
        if(from!=null&&to!=null&&!from.isBefore(to)) throw new AuditQueryException("from must be before to");
        String normalizedAction=blankToNull(action); String normalizedType=blankToNull(entityType);
        if(normalizedAction!=null&&!normalizedAction.matches("[A-Z_]{1,60}")) throw new AuditQueryException("Invalid action filter");
        if(normalizedType!=null&&!normalizedType.matches("[A-Z_]{1,40}")) throw new AuditQueryException("Invalid entity type filter");
        var specification = (org.springframework.data.jpa.domain.Specification<AuditEvent>) (root, query, criteria) -> {
            var predicates = new ArrayList<Predicate>();
            if (actor != null) predicates.add(criteria.equal(root.get("actorId"), actor));
            if (normalizedAction != null) predicates.add(criteria.equal(root.get("action"), normalizedAction));
            if (normalizedType != null) predicates.add(criteria.equal(root.get("entityType"), normalizedType));
            if (entityId != null) predicates.add(criteria.equal(root.get("entityId"), entityId));
            if (from != null) predicates.add(criteria.greaterThanOrEqualTo(root.get("occurredAt"), from));
            if (to != null) predicates.add(criteria.lessThan(root.get("occurredAt"), to));
            return criteria.and(predicates.toArray(Predicate[]::new));
        };
        var result=events.findAll(specification,
                PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"occurredAt").and(Sort.by(Sort.Direction.DESC,"id"))));
        return new AuditEventPageResponse(result.getContent().stream().map(AuditEventResponse::from).toList(),result.getNumber(),result.getSize(),result.getTotalElements(),result.getTotalPages(),result.isLast());
    }
    private String blankToNull(String value){return value==null||value.isBlank()?null:value.trim().toUpperCase(java.util.Locale.ROOT);}
}
