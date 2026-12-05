package com.procureflow.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "audit_events")
public class AuditEvent {
    @Id @Column(nullable = false, updatable = false) private UUID id;
    @Column(name = "actor_id", nullable = false, updatable = false) private UUID actorId;
    @Column(nullable = false, updatable = false, length = 60) private String action;
    @Column(name = "entity_type", nullable = false, updatable = false, length = 40) private String entityType;
    @Column(name = "entity_id", nullable = false, updatable = false) private UUID entityId;
    @Column(name = "occurred_at", nullable = false, updatable = false) private Instant occurredAt;
    @Column(name = "details", nullable = false, updatable = false, columnDefinition = "text") private String details;

    protected AuditEvent() { }
    public AuditEvent(UUID id, UUID actorId, String action, String entityType, UUID entityId, Instant occurredAt, String details) {
        this.id=id; this.actorId=actorId; this.action=action; this.entityType=entityType; this.entityId=entityId; this.occurredAt=occurredAt; this.details=details;
    }
    public UUID getId(){return id;} public UUID getActorId(){return actorId;} public String getAction(){return action;}
    public String getEntityType(){return entityType;} public UUID getEntityId(){return entityId;}
    public Instant getOccurredAt(){return occurredAt;} public String getDetails(){return details;}
}
