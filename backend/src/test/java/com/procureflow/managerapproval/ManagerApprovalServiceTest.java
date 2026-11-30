package com.procureflow.managerapproval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.employee.Employee;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.managerapproval.exception.ApprovalAccessException;
import com.procureflow.managerapproval.exception.ApprovalStateException;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.vendor.Vendor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ManagerApprovalServiceTest {
    @Mock private PurchaseRequestRepository requestRepository;
    @Mock private ApprovalDecisionRepository decisionRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private AuditService audit;
    @InjectMocks private ManagerApprovalService service;
    private UUID managerId;
    private Employee manager;
    private PurchaseRequest request;

    @BeforeEach
    void setUp() {
        managerId = UUID.randomUUID();
        manager = org.mockito.Mockito.mock(Employee.class);
        org.mockito.Mockito.lenient().when(manager.getId()).thenReturn(managerId);
        org.mockito.Mockito.lenient().when(employeeRepository.findByIdAndRoleAndActiveTrue(managerId, EmployeeRole.MANAGER))
                .thenReturn(Optional.of(manager));
        Employee requester = new Employee(UUID.randomUUID(), "Employee", "employee@example.com", "hash", managerId);
        Vendor vendor = new Vendor(UUID.randomUUID(), "Vendor", null, "vendor@example.com", null,
                null, null, null, null, null);
        request = new PurchaseRequest(UUID.randomUUID(), "PR-2026-000001", requester, manager, vendor,
                "Equipment", "Business need", LocalDate.now(), List.of(new PurchaseRequest.PurchaseRequestItemData(
                "Laptop", null, BigDecimal.ONE, new BigDecimal("10.00"))));
    }

    @Test
    void approvesPendingAssignedRequestAndRecordsManagerDecision() {
        when(requestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        when(requestRepository.saveAndFlush(request)).thenReturn(request);
        when(decisionRepository.saveAndFlush(any(ApprovalDecision.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.approve(managerId, request.getId());

        assertEquals(ApprovalDecisionType.APPROVED, result.decision());
        assertEquals(managerId, result.managerId());
        assertEquals(PurchaseRequestStatus.APPROVED, request.getStatus());
    }

    @Test
    void rejectsWithMandatoryReason() {
        assertThrows(ApprovalStateException.class, () -> service.reject(managerId, request.getId(), "  "));
        verify(requestRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void rejectsPendingRequestAndStoresReason() {
        when(requestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        when(requestRepository.saveAndFlush(request)).thenReturn(request);
        when(decisionRepository.saveAndFlush(any(ApprovalDecision.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        var result = service.reject(managerId, request.getId(), "Outside approved budget");
        assertEquals(ApprovalDecisionType.REJECTED, result.decision());
        assertEquals("Outside approved budget", result.reason());
        assertEquals(PurchaseRequestStatus.REJECTED, request.getStatus());
    }

    @Test
    void refusesUnauthorizedManagerAndSelfApproval() {
        UUID otherManager = UUID.randomUUID();
        Employee otherManagerEmployee = org.mockito.Mockito.mock(Employee.class);
        org.mockito.Mockito.lenient().when(employeeRepository.findByIdAndRoleAndActiveTrue(otherManager, EmployeeRole.MANAGER))
                .thenReturn(Optional.of(otherManagerEmployee));
        when(requestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        assertThrows(ApprovalAccessException.class, () -> service.approve(otherManager, request.getId()));

        Employee selfRequester = new Employee(managerId, "Manager", "manager@example.com", "hash", null);
        Vendor vendor = new Vendor(UUID.randomUUID(), "Vendor", null, "other-vendor@example.com", null,
                null, null, null, null, null);
        PurchaseRequest selfRequest = new PurchaseRequest(UUID.randomUUID(), "PR-2026-000002", selfRequester,
                manager, vendor, "Self", "Self approval", LocalDate.now(), List.of(
                new PurchaseRequest.PurchaseRequestItemData("Item", null, BigDecimal.ONE, BigDecimal.ONE)));
        when(requestRepository.findByIdForUpdate(selfRequest.getId())).thenReturn(Optional.of(selfRequest));
        assertThrows(ApprovalAccessException.class, () -> service.approve(managerId, selfRequest.getId()));
    }

    @Test
    void refusesDecisionForNonPendingRequest() {
        request.approve();
        when(requestRepository.findByIdForUpdate(request.getId())).thenReturn(Optional.of(request));
        assertThrows(ApprovalStateException.class, () -> service.approve(managerId, request.getId()));
        verify(decisionRepository, never()).saveAndFlush(any());
    }
}
