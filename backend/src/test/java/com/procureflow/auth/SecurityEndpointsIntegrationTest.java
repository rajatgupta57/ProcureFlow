package com.procureflow.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import com.procureflow.vendorupload.VendorUploadLinkService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.nio.file.Path;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityEndpointsIntegrationTest {
    private static final String TEST_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @TempDir static Path tempStorage;
    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> TEST_SECRET);
    }
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JwtService jwt;
    @Autowired private EmployeeRepository employees;
    @Autowired private VendorRepository vendors;
    @Autowired private PurchaseRequestRepository requests;
    @Autowired private PurchaseOrderRepository orders;
    @Autowired private VendorUploadLinkService uploadLinks;
    @Autowired private com.procureflow.audit.AuditService auditService;
    @Autowired private com.procureflow.audit.AuditEventRepository auditEvents;
    @Autowired private JdbcTemplate jdbc;
    @PersistenceContext private EntityManager entityManager;

    @Test
    void protectedEndpointsRejectMissingMalformedAndExpiredTokens() throws Exception {
        mvc.perform(get("/api/v1/vendors")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/vendors").header("Authorization", "Bearer nonsense"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/vendors").header("Authorization", "Bearer " + expiredToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginAuthenticatesAgainstBcryptWithoutReturningHash() throws Exception {
        Employee employee = createEmployee("login", null);
        String rawPassword = "valid-password";
        jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?",
                new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(rawPassword), employee.getId());
        entityManager.clear();
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("email", employee.getEmail(), "password", rawPassword))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("email", employee.getEmail(), "password", "incorrect"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void employeeCannotCallFinanceAndFinanceCannotCallManagerActions() throws Exception {
        Employee employee = createEmployee("employee", null);
        Employee finance = createUser("finance", EmployeeRole.FINANCE, null);
        mvc.perform(auth(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON)
                .content(validVendorBody()), employee)).andExpect(status().isForbidden());
        mvc.perform(auth(post(managerRoute(UUID.randomUUID()) + "/approvals/" + UUID.randomUUID() + "/approve"), finance))
                .andExpect(status().isForbidden());
    }

    @Test
    void employeesCannotReadAnotherEmployeesRequestsAndPathIdsDoNotChangeIdentity() throws Exception {
        Employee manager = createUser("manager", EmployeeRole.MANAGER, null);
        Employee employee = createEmployee("owner", manager.getId());
        Employee other = createEmployee("other", manager.getId());
        PurchaseRequest owned = createRequest(employee, manager);
        PurchaseRequest privateRequest = createRequest(other, manager);

        mvc.perform(auth(get(employeeRoute(other.getId()) + "/" + owned.getId()), employee))
                .andExpect(status().isOk());
        mvc.perform(auth(get(employeeRoute(employee.getId()) + "/" + privateRequest.getId()), employee))
                .andExpect(status().isNotFound());
    }

    @Test
    void purchaseRequestCreationIgnoresBodyIdentityClaims() throws Exception {
        Employee manager = createUser("body-manager", EmployeeRole.MANAGER, null);
        Employee actor = createEmployee("body-actor", manager.getId());
        Employee impersonated = createEmployee("body-other", manager.getId());
        Vendor vendor = createVendor();
        Map<String, Object> body = Map.of("title", "Business request", "description", "Work need",
                "requiredDate", LocalDate.now().plusDays(3).toString(), "vendorId", vendor.getId(),
                "employeeId", impersonated.getId(), "managerId", impersonated.getId(), "items", List.of(Map.of(
                        "itemName", "Paper", "quantity", 1, "estimatedUnitPrice", 10)));
        mvc.perform(auth(post(employeeRoute(impersonated.getId())).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(body)), actor))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestedById").value(actor.getId().toString()))
                .andExpect(jsonPath("$.assignedManagerId").value(manager.getId().toString()));
    }

    @Test
    void managersCanOnlyReadAndActOnAssignedRequests() throws Exception {
        Employee assigned = createUser("assigned-manager", EmployeeRole.MANAGER, null);
        Employee otherManager = createUser("other-manager", EmployeeRole.MANAGER, null);
        Employee employee = createEmployee("requester", assigned.getId());
        PurchaseRequest request = createRequest(employee, assigned);
        String target = managerRoute(otherManager.getId()) + "/approvals/" + request.getId();
        mvc.perform(auth(get(target), otherManager)).andExpect(status().isNotFound());
        mvc.perform(auth(post(target + "/approve"), otherManager)).andExpect(status().isForbidden());
        mvc.perform(auth(get(managerRoute(assigned.getId()) + "/approvals/" + request.getId()), assigned))
                .andExpect(status().isOk());
    }

    @Test
    void auditorIsReadOnlyAndAdminCanUseEmployeeAdministrationWithoutAssigningRoles() throws Exception {
        Employee auditor = createUser("auditor", EmployeeRole.AUDITOR, null);
        Employee admin = createUser("admin", EmployeeRole.ADMIN, null);
        mvc.perform(auth(get("/api/v1/purchase-orders"), auditor)).andExpect(status().isOk());
        mvc.perform(auth(post("/api/v1/vendors").contentType(MediaType.APPLICATION_JSON).content(validVendorBody()), auditor))
                .andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/employees"), admin)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/v1/employees"), createEmployee("ordinary", null)))
                .andExpect(status().isForbidden());

        String email = "provisioned-" + UUID.randomUUID() + "@example.test";
        mvc.perform(auth(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("fullName", "Provisioned", "email", email,
                                "password", "safe-password", "role", "ADMIN"))), admin))
                .andExpect(status().isCreated());
        org.junit.jupiter.api.Assertions.assertEquals("EMPLOYEE", jdbc.queryForObject(
                "SELECT role FROM users WHERE email = ?", String.class, email));
    }

    @Test
    void publicVendorValidationAndUploadRequireAValidSecureLinkButNoJwt() throws Exception {
        Employee manager = createUser("vendor-manager", EmployeeRole.MANAGER, null);
        Employee employee = createEmployee("vendor-owner", manager.getId());
        Employee finance = createUser("vendor-finance", EmployeeRole.FINANCE, null);
        Vendor vendor = createVendor();
        PurchaseRequest request = createRequest(employee, manager, vendor);
        PurchaseOrder order = new PurchaseOrder(UUID.randomUUID(), "PO-TEST-" + UUID.randomUUID(), request, vendor,
                finance, LocalDate.now(), List.of(new PurchaseOrder.PurchaseOrderItemData("Item", null,
                        BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("10.00"))), new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"));
        order.transitionTo(PurchaseOrderStatus.SENT);
        orders.saveAndFlush(order);
        String rawToken = uploadLinks.generate(finance.getId(), order.getId(), false).uploadUrl().substring(
                "/api/v1/vendor-upload/".length());

        mvc.perform(get("/api/v1/vendor-upload/" + rawToken)).andExpect(status().isOk());
        var invoice = new MockMultipartFile("invoice", "invoice", "application/json",
                mapper.writeValueAsBytes(Map.of("invoiceNumber", "V-" + UUID.randomUUID(), "invoiceDate",
                        LocalDate.now().toString(), "invoiceAmount", "10.00")));
        var pdf = new MockMultipartFile("file", "invoice.pdf", "application/pdf",
                "%PDF-test".getBytes(StandardCharsets.US_ASCII));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                        "/api/v1/vendor-upload/" + rawToken).file(invoice).file(pdf))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/vendor-upload/" + "A".repeat(43))).andExpect(status().isBadRequest());
    }

    @Test
    void auditEventsAreRestrictedToAuditorAndAdmin() throws Exception {
        Employee auditor = createUser("audit-auditor", EmployeeRole.AUDITOR, null);
        Employee admin = createUser("audit-admin", EmployeeRole.ADMIN, null);
        Employee finance = createUser("audit-finance", EmployeeRole.FINANCE, null);
        Employee manager = createUser("audit-manager", EmployeeRole.MANAGER, null);
        Employee employee = createEmployee("audit-employee", null);

        mvc.perform(auth(get("/api/v1/audit-events"), auditor)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/v1/audit-events"), admin)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/v1/audit-events"), finance)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/audit-events"), manager)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/audit-events"), employee)).andExpect(status().isForbidden());
    }

    @Test
    void auditEventByIdEnforcesRolesRedactionAnd404() throws Exception {
        Employee auditor = createUser("audit-id-auditor", EmployeeRole.AUDITOR, null);
        Employee admin = createUser("audit-id-admin", EmployeeRole.ADMIN, null);
        Employee finance = createUser("audit-id-finance", EmployeeRole.FINANCE, null);
        Employee manager = createUser("audit-id-manager", EmployeeRole.MANAGER, null);
        Employee employee = createEmployee("audit-id-employee", null);

        UUID targetId = UUID.randomUUID();
        auditService.record(finance.getId(), com.procureflow.audit.AuditAction.PAYMENT_RECORDED,
                "PAYMENT", targetId, Map.of("password", "super-secret", "rawToken", "tok-123", "invoiceNumber", "INV-AUDIT-1"));
        UUID eventId = auditEvents.findAll().stream()
                .filter(e -> e.getEntityId().equals(targetId))
                .findFirst().orElseThrow().getId();

        mvc.perform(get("/api/v1/audit-events/" + eventId)).andExpect(status().isUnauthorized());

        mvc.perform(auth(get("/api/v1/audit-events/" + eventId), auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId.toString()))
                .andExpect(jsonPath("$.details", org.hamcrest.Matchers.containsString("[REDACTED]")))
                .andExpect(jsonPath("$.details", org.hamcrest.Matchers.containsString("INV-AUDIT-1")))
                .andExpect(jsonPath("$.details", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("super-secret"))))
                .andExpect(jsonPath("$.details", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("tok-123"))));

        mvc.perform(auth(get("/api/v1/audit-events/" + eventId), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId.toString()));

        mvc.perform(auth(get("/api/v1/audit-events/" + UUID.randomUUID()), auditor))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Audit Event Not Found"))
                .andExpect(jsonPath("$.detail").exists());

        mvc.perform(auth(get("/api/v1/audit-events/" + eventId), employee)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/audit-events/" + eventId), manager)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/audit-events/" + eventId), finance)).andExpect(status().isForbidden());
    }

    @Test
    void purchaseOrdersInvoicesPaymentsAndUploadLinkManagementEnforceRoleRestrictions() throws Exception {
        Employee finance = createUser("sec-finance", EmployeeRole.FINANCE, null);
        Employee auditor = createUser("sec-auditor", EmployeeRole.AUDITOR, null);
        Employee admin = createUser("sec-admin", EmployeeRole.ADMIN, null);
        Employee employee = createEmployee("sec-employee", null);
        UUID randomId = UUID.randomUUID();

        // Read endpoints allow FINANCE, AUDITOR, ADMIN and reject EMPLOYEE
        for (Employee reader : List.of(finance, auditor, admin)) {
            mvc.perform(auth(get("/api/v1/purchase-orders"), reader)).andExpect(status().isOk());
            mvc.perform(auth(get("/api/v1/invoices"), reader)).andExpect(status().isOk());
            mvc.perform(auth(get("/api/v1/payments"), reader)).andExpect(status().isOk());
        }
        mvc.perform(auth(get("/api/v1/purchase-orders"), employee)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/invoices"), employee)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/payments"), employee)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/v1/purchase-orders/" + randomId + "/vendor-upload-link"), employee))
                .andExpect(status().isForbidden());

        // Write endpoints are restricted to FINANCE only (AUDITOR, ADMIN, EMPLOYEE are forbidden)
        byte[] poBody = mapper.writeValueAsBytes(Map.of(
                "purchaseRequestId", randomId, "vendorId", randomId, "orderDate", LocalDate.now().toString(),
                "items", List.of(Map.of("purchaseRequestItemId", randomId, "unitPrice", 10, "taxRate", 0))));
        byte[] poStatusBody = mapper.writeValueAsBytes(Map.of("status", "SENT"));
        byte[] resolutionBody = mapper.writeValueAsBytes(Map.of("status", "JUSTIFIED", "notes", "Approved variance"));
        byte[] paymentBody = mapper.writeValueAsBytes(Map.of(
                "transactionReference", "TXN-1", "paymentDate", LocalDate.now().toString(),
                "amount", 10, "paymentMethod", "BANK_TRANSFER", "notes", "Test"));
        byte[] paymentStatusBody = mapper.writeValueAsBytes(Map.of("status", "REVERSED", "reason", "Test reversal"));

        for (Employee nonFinance : List.of(auditor, admin, employee)) {
            mvc.perform(auth(post("/api/v1/purchase-orders").contentType(MediaType.APPLICATION_JSON).content(poBody), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(patch("/api/v1/purchase-orders/" + randomId + "/status").contentType(MediaType.APPLICATION_JSON).content(poStatusBody), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(patch("/api/v1/invoices/" + randomId + "/status").param("status", "VERIFIED"), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(post("/api/v1/invoices/" + randomId + "/processing"), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(patch("/api/v1/invoices/discrepancies/" + randomId + "/resolution").contentType(MediaType.APPLICATION_JSON).content(resolutionBody), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(post("/api/v1/payments/invoices/" + randomId).contentType(MediaType.APPLICATION_JSON).content(paymentBody), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(patch("/api/v1/payments/" + randomId + "/status").contentType(MediaType.APPLICATION_JSON).content(paymentStatusBody), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(post("/api/v1/purchase-orders/" + randomId + "/vendor-upload-link"), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(post("/api/v1/purchase-orders/" + randomId + "/vendor-upload-link/regenerate"), nonFinance))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(post("/api/v1/purchase-orders/" + randomId + "/vendor-upload-link/revoke"), nonFinance))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void deactivatedUsersCannotAuthenticateOrUsePreviouslyIssuedTokens() throws Exception {
        Employee user = createEmployee("deactivated", null);
        String rawPassword = "valid-password";
        String token = jwt.issue(user);
        jdbc.update("UPDATE users SET password_hash = ?, active = FALSE WHERE id = ?",
                new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(rawPassword), user.getId());
        entityManager.clear();

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("email", user.getEmail(), "password", rawPassword))))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/employees/" + user.getId() + "/purchase-requests")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void healthEndpointIsAccessibleWithoutAuthentication() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk());
    }

    @Test
    void adminCanProvisionUsersWithAnySupportedRoleAndLoginWithBcrypt() throws Exception {
        Employee admin = createUser("prov-admin", EmployeeRole.ADMIN, null);
        for (EmployeeRole role : EmployeeRole.values()) {
            String email = "prov-" + role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test";
            String rawPassword = "strong-password-123";
            mvc.perform(auth(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsBytes(Map.of("fullName", "User " + role.name(),
                                    "email", email, "password", rawPassword, "role", role.name()))), admin))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.role").value(role.name()))
                    .andExpect(jsonPath("$.email").value(email))
                    .andExpect(jsonPath("$.passwordHash").doesNotExist());

            org.junit.jupiter.api.Assertions.assertEquals(role.name(),
                    jdbc.queryForObject("SELECT role FROM users WHERE email = ?", String.class, email));

            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsBytes(Map.of("email", email, "password", rawPassword))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accessToken").exists());
        }
    }

    @Test
    void nonAdminUsersAndUnauthenticatedRequestsCannotProvisionOrChangeRoles() throws Exception {
        Employee target = createEmployee("role-target", null);
        byte[] provisionBody = mapper.writeValueAsBytes(Map.of("fullName", "Blocked",
                "email", "blocked-" + UUID.randomUUID() + "@example.test",
                "password", "strong-password-123", "role", "FINANCE"));
        byte[] roleBody = mapper.writeValueAsBytes(Map.of("role", "ADMIN"));

        mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(provisionBody))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/users/" + target.getId() + "/role").contentType(MediaType.APPLICATION_JSON).content(roleBody))
                .andExpect(status().isUnauthorized());

        for (EmployeeRole nonAdminRole : List.of(EmployeeRole.EMPLOYEE, EmployeeRole.MANAGER, EmployeeRole.FINANCE, EmployeeRole.AUDITOR)) {
            Employee actor = createUser("non-admin-" + nonAdminRole.name().toLowerCase(), nonAdminRole, null);
            mvc.perform(auth(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(provisionBody), actor))
                    .andExpect(status().isForbidden());
            mvc.perform(auth(patch("/api/v1/users/" + target.getId() + "/role").contentType(MediaType.APPLICATION_JSON).content(roleBody), actor))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void userProvisioningAndRoleUpdateValidateRolesEmailsAndMissingUsers() throws Exception {
        Employee admin = createUser("val-admin", EmployeeRole.ADMIN, null);
        Employee existing = createEmployee("val-existing", null);

        mvc.perform(auth(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("fullName", "Bad Role",
                                "email", "badrole-" + UUID.randomUUID() + "@example.test",
                                "password", "strong-password-123", "role", "SUPERADMIN"))), admin))
                .andExpect(status().isBadRequest());

        mvc.perform(auth(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("fullName", "Dup Email",
                                "email", existing.getEmail(),
                                "password", "strong-password-123", "role", "FINANCE"))), admin))
                .andExpect(status().isConflict());

        mvc.perform(auth(patch("/api/v1/users/" + existing.getId() + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"SUPERADMIN\"}"), admin))
                .andExpect(status().isBadRequest());

        mvc.perform(auth(patch("/api/v1/users/" + existing.getId() + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"), admin))
                .andExpect(status().isBadRequest());

        mvc.perform(auth(patch("/api/v1/users/" + UUID.randomUUID() + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("role", "AUDITOR"))), admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void roleUpdateTakesEffectImmediatelyForPreviouslyIssuedJwt() throws Exception {
        Employee admin = createUser("live-admin", EmployeeRole.ADMIN, null);
        Employee user = createEmployee("live-user", null);
        String existingJwt = jwt.issue(user);

        mvc.perform(get("/api/v1/purchase-orders").header("Authorization", "Bearer " + existingJwt))
                .andExpect(status().isForbidden());

        mvc.perform(auth(patch("/api/v1/users/" + user.getId() + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("role", "FINANCE"))), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("FINANCE"));

        mvc.perform(get("/api/v1/purchase-orders").header("Authorization", "Bearer " + existingJwt))
                .andExpect(status().isOk());

        mvc.perform(auth(patch("/api/v1/users/" + user.getId() + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("role", "EMPLOYEE"))), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));

        mvc.perform(get("/api/v1/purchase-orders").header("Authorization", "Bearer " + existingJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void existingEmployeeUpdateEndpointCannotEscalateRole() throws Exception {
        Employee admin = createUser("esc-admin", EmployeeRole.ADMIN, null);
        Employee employee = createEmployee("esc-emp", null);

        mvc.perform(auth(put("/api/v1/employees/" + employee.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("fullName", "Updated Name",
                                "email", employee.getEmail(), "role", "ADMIN"))), admin))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertEquals("EMPLOYEE",
                jdbc.queryForObject("SELECT role FROM users WHERE id = ?", String.class, employee.getId()));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, Employee user) {
        return request.header("Authorization", "Bearer " + jwt.issue(user));
    }
    private byte[] validVendorBody() throws Exception {
        return mapper.writeValueAsBytes(Map.of("companyName", "Example Vendor", "email",
                UUID.randomUUID() + "@example.test"));
    }
    private Employee createEmployee(String suffix, UUID managerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, manager_id, active) VALUES (?, ?, ?, ?, 'EMPLOYEE', ?, TRUE)",
                id, suffix, suffix + "-" + id + "@example.test", "not-used", managerId);
        return employees.findById(id).orElseThrow();
    }
    private Employee createUser(String suffix, EmployeeRole role, UUID managerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password_hash, role, manager_id, active) VALUES (?, ?, ?, ?, ?, ?, TRUE)",
                id, suffix, suffix + "-" + id + "@example.test", "not-used", role.name(), managerId);
        return employees.findById(id).orElseThrow();
    }
    private Vendor createVendor() {
        return vendors.saveAndFlush(new Vendor(UUID.randomUUID(), "Test Vendor", null,
                UUID.randomUUID() + "@example.test", null, null, null, null, null, null));
    }
    private PurchaseRequest createRequest(Employee employee, Employee manager) { return createRequest(employee, manager, createVendor()); }
    private PurchaseRequest createRequest(Employee employee, Employee manager, Vendor vendor) {
        return requests.saveAndFlush(new PurchaseRequest(UUID.randomUUID(), "PR-TEST-" + UUID.randomUUID(), employee,
                manager, vendor, "Request", "Reason", LocalDate.now().plusDays(2),
                List.of(new PurchaseRequest.PurchaseRequestItemData("Item", null, BigDecimal.ONE, new BigDecimal("10.00")))));
    }
    private String employeeRoute(UUID id) { return "/api/v1/employees/" + id + "/purchase-requests"; }
    private String managerRoute(UUID id) { return "/api/v1/managers/" + id; }
    private String expiredToken() throws Exception {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String header = encoder.encodeToString(mapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
        String payload = encoder.encodeToString(mapper.writeValueAsBytes(Map.of("sub", UUID.randomUUID().toString(),
                "email", "expired@example.test", "role", "EMPLOYEE", "iat", 1, "exp", 1)));
        String input = header + "." + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(TEST_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return input + "." + encoder.encodeToString(mac.doFinal(input.getBytes(StandardCharsets.US_ASCII)));
    }
}
