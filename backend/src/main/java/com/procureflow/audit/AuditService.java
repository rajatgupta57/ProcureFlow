package com.procureflow.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.audit.dto.AuditActorSummary;
import com.procureflow.audit.dto.AuditEventPageResponse;
import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i)^(password|api[_-]?key|secret|jwt|authorization|upload[_-]?token|raw[_-]?token|access[_-]?token|refresh[_-]?token)$");
    private static final Pattern JWT_TOKEN = Pattern.compile(
            "eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");

    private final AuditEventRepository events;
    private final EmployeeRepository employees;
    private final ObjectMapper mapper;
    public AuditService(AuditEventRepository events, EmployeeRepository employees) {
        this.events=events; this.employees=employees; this.mapper=new ObjectMapper().findAndRegisterModules();
    }
    @Transactional
    public void record(UUID actor, AuditAction action, String entityType, UUID entityId, Map<String, ?> details) {
        try {
            Object sanitized = details == null ? Map.of() : sanitizeMap(details);
            String safeDetails = JWT_TOKEN.matcher(mapper.writeValueAsString(sanitized)).replaceAll("[REDACTED]");
            events.saveAndFlush(new AuditEvent(UUID.randomUUID(),actor,action.name(),entityType,entityId,Instant.now(),safeDetails));
        }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not serialize audit details", ex); }
    }

    private Map<String, Object> sanitizeMap(Map<?, ?> source) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            String key = String.valueOf(entry.getKey());
            out.put(key, SENSITIVE_KEY.matcher(key).matches() ? "[REDACTED]" : sanitizeValue(entry.getValue()));
        }
        return out;
    }

    private Object sanitizeValue(Object value) {
        if (value instanceof Map<?, ?> nested) {
            return sanitizeMap(nested);
        }
        if (value instanceof Collection<?> collection) {
            List<Object> out = new ArrayList<>(collection.size());
            for (Object item : collection) {
                out.add(sanitizeValue(item));
            }
            return out;
        }
        if (value instanceof String str) {
            return JWT_TOKEN.matcher(str).replaceAll("[REDACTED]");
        }
        return value;
    }
    @Transactional(readOnly = true)
    public List<AuditActorSummary> listActors(UUID requester) {
        requireAuditAccess(requester);
        return employees.findAllByOrderByFullNameAsc().stream()
                .map(e -> new AuditActorSummary(e.getId(), e.getFullName(), e.getEmail(), e.getRole()))
                .toList();
    }

    @Transactional(readOnly=true)
    public AuditEventResponse getById(UUID requester, UUID id) {
        requireAuditAccess(requester);
        AuditEvent event = events.findById(id)
                .orElseThrow(() -> new AuditEventNotFoundException(id));
        Employee actor = employees.findById(event.getActorId()).orElse(null);
        return AuditEventResponse.from(
                event,
                actor != null ? actor.getFullName() : null,
                actor != null ? actor.getEmail() : null);
    }

    @Transactional(readOnly=true)
    public AuditEventPageResponse searchWithRawActorId(UUID requester, String rawActorId, String action, String entityType,
            UUID entityId, Instant from, Instant to, int page, int size) {
        UUID actor = parseActorUuid(rawActorId);
        return search(requester, actor, action, entityType, entityId, from, to, page, size);
    }

    @Transactional(readOnly=true)
    public AuditEventPageResponse search(UUID requester, UUID actor, String action, String entityType,
            UUID entityId, Instant from, Instant to, int page, int size) {
        requireAuditAccess(requester);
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
        Set<UUID> actorIds = result.getContent().stream().map(AuditEvent::getActorId).collect(Collectors.toSet());
        Map<UUID, Employee> actorsById = actorIds.isEmpty()
                ? Map.of()
                : employees.findAllById(actorIds).stream()
                        .collect(Collectors.toMap(Employee::getId, Function.identity()));
        List<AuditEventResponse> items = result.getContent().stream()
                .map(event -> {
                    Employee actorUser = actorsById.get(event.getActorId());
                    return AuditEventResponse.from(
                            event,
                            actorUser != null ? actorUser.getFullName() : null,
                            actorUser != null ? actorUser.getEmail() : null);
                })
                .toList();
        return new AuditEventPageResponse(items,result.getNumber(),result.getSize(),result.getTotalElements(),result.getTotalPages(),result.isLast());
    }

    private UUID parseActorUuid(String rawActorId) {
        String normalized = blankToNull(rawActorId);
        if (normalized == null) {
            return null;
        }
        try {
            return UUID.fromString(normalized);
        } catch (IllegalArgumentException ex) {
            throw new AuditQueryException("actorId must be a valid UUID");
        }
    }
    private void requireAuditAccess(UUID requester) {
        if (!employees.existsByIdAndRoleAndActiveTrue(requester, EmployeeRole.AUDITOR)
                && !employees.existsByIdAndRoleAndActiveTrue(requester, EmployeeRole.ADMIN)) {
            throw new AuditAccessException();
        }
    }

    private String blankToNull(String value){return value==null||value.isBlank()?null:value.trim().toUpperCase(java.util.Locale.ROOT);}
}
