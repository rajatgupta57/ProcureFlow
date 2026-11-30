package com.procureflow.audit;

import com.procureflow.audit.dto.AuditEventPageResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-events")
public class AuditController {
    private final AuditService service;
    public AuditController(AuditService service){this.service=service;}
    @GetMapping public AuditEventPageResponse search(@RequestParam UUID auditorId,
            @RequestParam(required=false) UUID actorId, @RequestParam(required=false) String action,
            @RequestParam(required=false) String entityType, @RequestParam(required=false) UUID entityId,
            @RequestParam(required=false) Instant from, @RequestParam(required=false) Instant to,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size){
        return service.search(auditorId,actorId,action,entityType,entityId,from,to,page,size);
    }
}
