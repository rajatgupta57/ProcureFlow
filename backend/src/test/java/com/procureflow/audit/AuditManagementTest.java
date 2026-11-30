package com.procureflow.audit;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

@SpringBootTest
class AuditManagementTest {
    @Autowired private AuditService audit;
    @Autowired private AuditEventRepository events;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void persistsActorAndFiltersWithStablePagination() {
        UUID auditor = createUser("AUDITOR");
        UUID actor = UUID.randomUUID();
        UUID otherActor = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        audit.record(actor, AuditAction.PAYMENT_RECORDED, "PAYMENT", target, Map.of("amount", "10.00"));
        audit.record(actor, AuditAction.PAYMENT_STATUS_CHANGED, "PAYMENT", target, Map.of("status", "REVERSED"));
        audit.record(otherActor, AuditAction.PAYMENT_RECORDED, "PAYMENT", target, Map.of("amount", "20.00"));

        Instant from = Instant.now().minusSeconds(30);
        Instant to = Instant.now().plusSeconds(30);
        var first = audit.search(auditor, actor, null, "PAYMENT", target, from, to, 0, 1);
        var second = audit.search(auditor, actor, null, "PAYMENT", target, from, to, 1, 1);

        assertEquals(2, first.totalElements());
        assertEquals(2, first.totalPages());
        assertEquals(1, first.items().size());
        assertEquals(actor, first.items().getFirst().actorId());
        assertEquals(actor, second.items().getFirst().actorId());
        assertNotEquals(first.items().getFirst().id(), second.items().getFirst().id());
        assertEquals(1, audit.search(auditor, actor, "PAYMENT_RECORDED", "PAYMENT", target, from, to, 0, 20).totalElements());
    }

    @Test
    void onlyAnActiveAuditorCanReadAuditEvents() {
        UUID employee = createUser("EMPLOYEE");
        assertThrows(AuditAccessException.class,
                () -> audit.search(employee, null, null, null, null, null, null, 0, 20));
        assertThrows(AuditAccessException.class,
                () -> audit.search(UUID.randomUUID(), null, null, null, null, null, null, 0, 20));
    }

    @Test
    void controllerExposesOnlyReadOnlyGetMapping() {
        var mapped = java.util.Arrays.stream(AuditController.class.getDeclaredMethods()).toList();
        assertEquals(1, mapped.stream().filter(method -> method.isAnnotationPresent(GetMapping.class)).count());
        assertTrue(mapped.stream().noneMatch(method -> method.isAnnotationPresent(PostMapping.class)
                || method.isAnnotationPresent(PutMapping.class) || method.isAnnotationPresent(PatchMapping.class)
                || method.isAnnotationPresent(DeleteMapping.class)));
    }

    @Test
    void databaseRejectsAuditEventUpdatesAndDeletes() {
        UUID id = UUID.randomUUID();
        events.saveAndFlush(new AuditEvent(id, UUID.randomUUID(), AuditAction.PAYMENT_RECORDED.name(),
                "PAYMENT", UUID.randomUUID(), Instant.now(), "{}"));
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

        assertThrows(DataAccessException.class, () -> transactions.executeWithoutResult(status ->
                jdbc.update("UPDATE audit_events SET details = '{}' WHERE id = ?", id)));
        assertThrows(DataAccessException.class, () -> transactions.executeWithoutResult(status ->
                jdbc.update("DELETE FROM audit_events WHERE id = ?", id)));
        assertTrue(events.existsById(id));
    }

    private UUID createUser(String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, active) VALUES (?, ?, ?, ?, ?, TRUE)",
                id, "Audit Test " + role, id + "@audit-test.invalid", "test-hash", role);
        return id;
    }
}
