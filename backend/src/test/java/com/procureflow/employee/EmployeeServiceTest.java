package com.procureflow.employee;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.employee.dto.EmployeeRequest;
import com.procureflow.employee.dto.EmployeeUpdateRequest;
import com.procureflow.employee.dto.UserProvisionRequest;
import com.procureflow.employee.exception.DuplicateEmployeeException;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.employee.exception.InvalidManagerException;
import com.procureflow.employee.exception.InvalidUserQueryException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {
    @Mock private EmployeeRepository employeeRepository;
    @Mock private BCryptPasswordEncoder passwordEncoder;
    @InjectMocks private EmployeeService employeeService;

    @Test
    void createStoresOnlyEncodedPasswordAndFixedEmployeeRole() {
        when(employeeRepository.existsByEmailIgnoreCase("alex@example.com")).thenReturn(false);
        when(passwordEncoder.encode("strong-password")).thenReturn("bcrypt-hash");
        when(employeeRepository.saveAndFlush(any(Employee.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = employeeService.create(new EmployeeRequest(" Alex Employee ", "Alex@Example.com",
                "strong-password", null));

        ArgumentCaptor<Employee> captor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository).saveAndFlush(captor.capture());
        assertEquals("Alex Employee", response.fullName());
        assertEquals("alex@example.com", response.email());
        assertEquals(EmployeeRole.EMPLOYEE, captor.getValue().getRole());
        assertEquals("bcrypt-hash", readPasswordHash(captor.getValue()));
        assertNotEquals("strong-password", readPasswordHash(captor.getValue()));
        assertFalse(response.toString().contains("bcrypt-hash"));
    }

    @Test
    void createHashesInitialPasswordWithBcrypt() {
        EmployeeService serviceWithBcrypt = new EmployeeService(employeeRepository, new BCryptPasswordEncoder());
        when(employeeRepository.existsByEmailIgnoreCase("alex@example.com")).thenReturn(false);
        when(employeeRepository.saveAndFlush(any(Employee.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        serviceWithBcrypt.create(new EmployeeRequest("Alex", "alex@example.com", "strong-password", null));

        ArgumentCaptor<Employee> captor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository).saveAndFlush(captor.capture());
        String hash = readPasswordHash(captor.getValue());
        assertNotEquals("strong-password", hash);
        org.junit.jupiter.api.Assertions.assertTrue(new BCryptPasswordEncoder().matches("strong-password", hash));
    }

    @Test
    void createRejectsDuplicateEmailBeforeEncodingOrSaving() {
        when(employeeRepository.existsByEmailIgnoreCase("alex@example.com")).thenReturn(true);

        assertThrows(DuplicateEmployeeException.class, () -> employeeService.create(
                new EmployeeRequest("Alex", "alex@example.com", "strong-password", null)));

        verify(passwordEncoder, never()).encode(any());
        verify(employeeRepository, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsInvalidManager() {
        UUID managerId = UUID.randomUUID();
        when(employeeRepository.existsByEmailIgnoreCase("alex@example.com")).thenReturn(false);
        when(employeeRepository.findByIdAndRoleAndActiveTrue(managerId, EmployeeRole.MANAGER))
                .thenReturn(Optional.empty());

        assertThrows(InvalidManagerException.class, () -> employeeService.create(
                new EmployeeRequest("Alex", "alex@example.com", "strong-password", managerId)));
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void updateChangesProfileButDoesNotChangePassword() {
        UUID id = UUID.randomUUID();
        Employee employee = new Employee(id, "Alex", "alex@example.com", "existing-hash", null);
        when(employeeRepository.findById(id)).thenReturn(Optional.of(employee));
        when(employeeRepository.existsByEmailIgnoreCaseAndIdNot("alex.new@example.com", id)).thenReturn(false);
        when(employeeRepository.saveAndFlush(employee)).thenReturn(employee);

        var response = employeeService.update(id,
                new EmployeeUpdateRequest("Alex New", "alex.new@example.com", null));

        assertEquals("Alex New", response.fullName());
        assertEquals("alex.new@example.com", response.email());
        assertEquals("existing-hash", readPasswordHash(employee));
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void deactivateSoftDeactivatesEmployee() {
        UUID id = UUID.randomUUID();
        Employee employee = new Employee(id, "Alex", "alex@example.com", "hash", null);
        when(employeeRepository.findById(id)).thenReturn(Optional.of(employee));
        when(employeeRepository.save(employee)).thenReturn(employee);

        var response = employeeService.deactivate(id);

        assertFalse(response.active());
        verify(employeeRepository).save(employee);
        verify(employeeRepository, never()).delete(any(Employee.class));
    }

    @Test
    void provisionUserStoresEncodedPasswordAndRequestedRole() {
        when(employeeRepository.existsByEmailIgnoreCase("finance@example.com")).thenReturn(false);
        when(passwordEncoder.encode("strong-password")).thenReturn("bcrypt-hash");
        when(employeeRepository.saveAndFlush(any(Employee.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = employeeService.provisionUser(new UserProvisionRequest(
                " Finance Lead ", "Finance@Example.com", "strong-password", EmployeeRole.FINANCE, null));

        ArgumentCaptor<Employee> captor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository).saveAndFlush(captor.capture());
        assertEquals("Finance Lead", response.fullName());
        assertEquals("finance@example.com", response.email());
        assertEquals(EmployeeRole.FINANCE, response.role());
        assertEquals(EmployeeRole.FINANCE, captor.getValue().getRole());
        assertEquals("bcrypt-hash", readPasswordHash(captor.getValue()));
        assertFalse(response.toString().contains("bcrypt-hash"));
    }

    @Test
    void provisionUserRejectsDuplicateEmailAndInvalidManager() {
        when(employeeRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);
        assertThrows(DuplicateEmployeeException.class, () -> employeeService.provisionUser(
                new UserProvisionRequest("Dup", "dup@example.com", "strong-password", EmployeeRole.AUDITOR, null)));
        verify(passwordEncoder, never()).encode(any());

        UUID badManager = UUID.randomUUID();
        when(employeeRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(employeeRepository.findByIdAndRoleAndActiveTrue(badManager, EmployeeRole.MANAGER))
                .thenReturn(Optional.empty());
        assertThrows(InvalidManagerException.class, () -> employeeService.provisionUser(
                new UserProvisionRequest("New", "new@example.com", "strong-password", EmployeeRole.EMPLOYEE, badManager)));
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void updateRoleChangesRoleForAnyExistingUserAndRejectsMissingUser() {
        UUID id = UUID.randomUUID();
        Employee user = new Employee(id, "Fin", "fin@example.com", "hash", EmployeeRole.FINANCE, null);
        when(employeeRepository.findById(id)).thenReturn(Optional.of(user));
        when(employeeRepository.saveAndFlush(user)).thenReturn(user);

        var response = employeeService.updateRole(id, EmployeeRole.AUDITOR);

        assertEquals(EmployeeRole.AUDITOR, response.role());
        assertEquals(EmployeeRole.AUDITOR, user.getRole());

        UUID missingId = UUID.randomUUID();
        when(employeeRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThrows(EmployeeNotFoundException.class,
                () -> employeeService.updateRole(missingId, EmployeeRole.ADMIN));
    }

    @Test
    @SuppressWarnings("unchecked")
    void listUsersValidatesPaginationAndReturnsSafePage() {
        Employee fin = new Employee(UUID.randomUUID(), "Fin User", "fin@example.com", "secret-hash",
                EmployeeRole.FINANCE, null);
        when(employeeRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(fin)));

        var page = employeeService.listUsers(EmployeeRole.FINANCE, true, "fin", 0, 20);

        assertEquals(1, page.content().size());
        assertEquals(EmployeeRole.FINANCE, page.content().getFirst().role());
        assertFalse(page.content().getFirst().toString().contains("secret-hash"));
        assertThrows(InvalidUserQueryException.class,
                () -> employeeService.listUsers(null, null, null, -1, 20));
        assertThrows(InvalidUserQueryException.class,
                () -> employeeService.listUsers(null, null, null, 0, 101));
    }

    @Test
    void getUserByIdReturnsAnyRoleAndRejectsMissing() {
        UUID id = UUID.randomUUID();
        Employee auditor = new Employee(id, "Aud User", "aud@example.com", "secret-hash",
                EmployeeRole.AUDITOR, null);
        when(employeeRepository.findById(id)).thenReturn(Optional.of(auditor));

        var response = employeeService.getUserById(id);
        assertEquals(EmployeeRole.AUDITOR, response.role());
        assertFalse(response.toString().contains("secret-hash"));

        UUID missingId = UUID.randomUUID();
        when(employeeRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThrows(EmployeeNotFoundException.class, () -> employeeService.getUserById(missingId));
    }

    private String readPasswordHash(Employee employee) {
        try {
            var field = Employee.class.getDeclaredField("passwordHash");
            field.setAccessible(true);
            return (String) field.get(employee);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}
