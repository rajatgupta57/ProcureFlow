package com.procureflow.audit;

import com.procureflow.audit.dto.AuditEventPageResponse;
import com.procureflow.audit.dto.AuditEventResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.procureflow.auth.AuthPrincipal;

@RestController
@RequestMapping("/api/v1/audit-events")
public class AuditController {
    private final AuditService service;
    public AuditController(AuditService service){this.service=service;}
    @GetMapping @PreAuthorize("hasAnyRole('AUDITOR','ADMIN')") public AuditEventPageResponse search(@AuthenticationPrincipal AuthPrincipal actor,
            @RequestParam(required=false) UUID actorId, @RequestParam(required=false) String action,
            @RequestParam(required=false) String entityType, @RequestParam(required=false) UUID entityId,
            @RequestParam(required=false) Instant from, @RequestParam(required=false) Instant to,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size){
        return service.search(actor.id(),actorId,action,entityType,entityId,from,to,page,size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('AUDITOR','ADMIN')")
    public AuditEventResponse getById(@AuthenticationPrincipal AuthPrincipal actor, @PathVariable UUID id) {
        return service.getById(actor.id(), id);
    }
}
