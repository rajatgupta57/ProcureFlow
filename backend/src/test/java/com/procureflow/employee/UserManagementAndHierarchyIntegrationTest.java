package com.procureflow.employee;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.auth.JwtService;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserManagementAndHierarchyIntegrationTest {
    private static final String TEST_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @TempDir static Path tempStorage;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> TEST_SECRET);
    }

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private EmployeeRepository employees;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private BCryptPasswordEncoder encoder;

    @Test
    void adminCanManageAllRolesReactivateUsersAndGenerateAuditEvents() throws Exception {
        Employee admin = saveUser("Admin One", EmployeeRole.ADMIN, true, null);
        Employee finance = saveUser("Fin User", EmployeeRole.FINANCE, true, null);
        String adminToken = jwt.issue(admin);
        String financeToken = jwt.issue(finance);

        // Non-ADMIN rejected
        mvc.perform(get("/api/v1/users/managers/active")
                        .header("Authorization", "Bearer " + financeToken))
                .andExpect(status().isForbidden());

        // Create user
        String newEmail = "created-" + UUID.randomUUID().toString().substring(0, 6) + "@procureflow.test";
        mvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Created Finance",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "FINANCE"
                                }
                                """.formatted(newEmail)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("FINANCE"))
                .andExpect(jsonPath("$.active").value(true));

        Employee created = employees.findByEmailIgnoreCase(newEmail).orElseThrow();

        // Update non-EMPLOYEE profile
        mvc.perform(put("/api/v1/users/" + created.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Updated Finance",
                                  "email": "%s"
                                }
                                """.formatted(newEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Updated Finance"));

        // Duplicate email rejected
        mvc.perform(put("/api/v1/users/" + created.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Updated Finance",
                                  "email": "%s"
                                }
                                """.formatted(finance.getEmail())))
                .andExpect(status().isConflict());

        // Self-role modification and self-deactivation rejected
        mvc.perform(patch("/api/v1/users/" + admin.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"EMPLOYEE\"}"))
                .andExpect(status().isConflict());

        mvc.perform(patch("/api/v1/users/" + admin.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // Deactivate and reactivate user
        mvc.perform(patch("/api/v1/users/" + created.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        assertFalse(employees.findById(created.getId()).orElseThrow().isActive());

        // Deactivated user login fails
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password123!"}
                                """.formatted(newEmail)))
                .andExpect(status().isUnauthorized());

        // Reactivate user
        mvc.perform(patch("/api/v1/users/" + created.getId() + "/reactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        assertTrue(employees.findById(created.getId()).orElseThrow().isActive());

        // Reactivating already active user rejected
        mvc.perform(patch("/api/v1/users/" + created.getId() + "/reactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // Reactivated user can log in again
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password123!"}
                                """.formatted(newEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        var userAudits = auditEvents.findAll().stream()
                .filter(e -> e.getEntityId().equals(created.getId()))
                .toList();
        assertTrue(userAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.USER_CREATED.name())));
        assertTrue(userAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.USER_UPDATED.name())));
        assertTrue(userAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.USER_DEACTIVATED.name())));
        assertTrue(userAudits.stream().anyMatch(e -> e.getAction().equals(AuditAction.USER_REACTIVATED.name())));
        assertTrue(userAudits.stream().noneMatch(e -> e.getDetails().contains("Password123!")));
    }

    @Test
    void enforcesManagerHierarchyValidationAndActiveManagerLookup() throws Exception {
        Employee admin = saveUser("Admin Hier", EmployeeRole.ADMIN, true, null);
        Employee m1 = saveUser("Manager One", EmployeeRole.MANAGER, true, null);
        Employee m2 = saveUser("Manager Two", EmployeeRole.MANAGER, true, m1.getId());
        Employee inactiveMgr = saveUser("Inactive Mgr", EmployeeRole.MANAGER, false, null);
        Employee emp = saveUser("Emp Hier", EmployeeRole.EMPLOYEE, true, m1.getId());
        String adminToken = jwt.issue(admin);

        // Active managers lookup excludes inactive managers
        mvc.perform(get("/api/v1/users/managers/active")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='%s')]".formatted(m1.getId())).exists())
                .andExpect(jsonPath("$[?(@.id=='%s')]".formatted(inactiveMgr.getId())).doesNotExist());

        // Self-manager rejected
        mvc.perform(put("/api/v1/users/" + m1.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Manager One","email":"%s","managerId":"%s"}
                                """.formatted(m1.getEmail(), m1.getId())))
                .andExpect(status().isBadRequest());

        // Inactive manager rejected
        mvc.perform(put("/api/v1/users/" + emp.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Emp Hier","email":"%s","managerId":"%s"}
                                """.formatted(emp.getEmail(), inactiveMgr.getId())))
                .andExpect(status().isBadRequest());

        // Indirect circular hierarchy rejected: m2 reports to m1, so m1 cannot report to m2
        mvc.perform(put("/api/v1/users/" + m1.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Manager One","email":"%s","managerId":"%s"}
                                """.formatted(m1.getEmail(), m2.getId())))
                .andExpect(status().isBadRequest());

        // Changing role of manager with active direct reports rejected
        mvc.perform(patch("/api/v1/users/" + m1.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"EMPLOYEE\"}"))
                .andExpect(status().isConflict());

        assertEquals(m1.getId(), employees.findById(emp.getId()).orElseThrow().getManagerId());
    }

    private Employee saveUser(String name, EmployeeRole role, boolean active, UUID managerId) {
        Employee user = new Employee(
                UUID.randomUUID(),
                name,
                name.toLowerCase().replace(" ", "-") + "-" + UUID.randomUUID().toString().substring(0, 6) + "@procureflow.test",
                encoder.encode("Secret123!"),
                role,
                managerId);
        if (!active) {
            user.deactivate();
        }
        return employees.saveAndFlush(user);
    }
}
