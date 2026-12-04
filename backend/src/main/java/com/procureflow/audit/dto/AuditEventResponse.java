package com.procureflow.audit.dto;

import com.procureflow.audit.AuditEvent;
import java.time.Instant;
import java.util.UUID;

public record AuditEventResponse(
        UUID id,
        UUID actorId,
        String actorName,
        String actorEmail,
        String action,
        String entityType,
        UUID entityId,
        Instant occurredAt,
        String details) {

    public AuditEventResponse(UUID id, UUID actorId, String action, String entityType,
            UUID entityId, Instant occurredAt, String details) {
        this(id, actorId, null, null, action, entityType, entityId, occurredAt, details);
    }

    public static AuditEventResponse from(AuditEvent e) {
        return from(e, null, null);
    }

    public static AuditEventResponse from(AuditEvent e, String actorName, String actorEmail) {
        return new AuditEventResponse(
                e.getId(),
                e.getActorId(),
                actorName,
                actorEmail,
                e.getAction(),
                e.getEntityType(),
                e.getEntityId(),
                e.getOccurredAt(),
                e.getDetails());
    }
}
