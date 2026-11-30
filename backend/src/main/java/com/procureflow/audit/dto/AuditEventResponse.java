package com.procureflow.audit.dto;

import com.procureflow.audit.AuditEvent;
import java.time.Instant;
import java.util.UUID;

public record AuditEventResponse(UUID id, UUID actorId, String action, String entityType, UUID entityId,
        Instant occurredAt, String details) {
    public static AuditEventResponse from(AuditEvent e) { return new AuditEventResponse(e.getId(),e.getActorId(),e.getAction(),e.getEntityType(),e.getEntityId(),e.getOccurredAt(),e.getDetails()); }
}
