package com.procureflow.audit;

import com.procureflow.audit.dto.AuditActorSummary;
import com.procureflow.audit.dto.AuditEventPageResponse;
import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.auth.AuthPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-events")
public class AuditController {
    private final AuditService service;
    public AuditController(AuditService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('AUDITOR','ADMIN')")
    public AuditEventPageResponse search(@AuthenticationPrincipal AuthPrincipal actor,
            @RequestParam(required = false) String actorId, @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType, @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.searchWithRawActorId(actor.id(), actorId, action, entityType, entityId, from, to, page, size);
    }

    @GetMapping("/actors")
    @PreAuthorize("hasAnyRole('AUDITOR','ADMIN')")
    public List<AuditActorSummary> listActors(@AuthenticationPrincipal AuthPrincipal actor) {
        return service.listActors(actor.id());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('AUDITOR','ADMIN')")
    public AuditEventResponse getById(@AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID id) {
        return service.getById(actor.id(), id);
    }
}
