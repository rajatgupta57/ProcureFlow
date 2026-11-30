-- Audit records keep the actor's UUID as a historical identifier. User accounts may
-- later be purged without cascading into, or blocking, the immutable audit trail.
ALTER TABLE audit_events DROP CONSTRAINT audit_events_actor_id_fkey;
