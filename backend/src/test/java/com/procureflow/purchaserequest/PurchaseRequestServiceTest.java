package com.procureflow.purchaserequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.employee.Employee;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.purchaserequest.dto.PurchaseRequestItemRequest;
import com.procureflow.purchaserequest.dto.PurchaseRequestRequest;
import com.procureflow.purchaserequest.exception.InvalidPurchaseRequestException;
import com.procureflow.purchaserequest.exception.PurchaseRequestNotFoundException;
import com.procureflow.purchaserequest.exception.PurchaseRequestStateException;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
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
import org.springframework.data.domain.PageImpl;

@ExtendWith(MockitoExtension.class)
class PurchaseRequestServiceTest {
    @Mock private PurchaseRequestRepository purchaseRequestRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private VendorRepository vendorRepository;
    @Mock private AuditService audit;
    @InjectMocks private PurchaseRequestService purchaseRequestService;

    private UUID employeeId;
    private UUID managerId;
    private UUID vendorId;
    private Employee employee;
    private Employee manager;
    private Vendor vendor;

    @BeforeEach
    void setUp() {
        employeeId = UUID.randomUUID();
        managerId = UUID.randomUUID();
        vendorId = UUID.randomUUID();
        employee = new Employee(employeeId, "Alex Employee", "alex@example.com", "hash", managerId);
        manager = org.mockito.Mockito.mock(Employee.class);
        lenient().when(manager.getId()).thenReturn(managerId);
        lenient().when(manager.getRole()).thenReturn(EmployeeRole.MANAGER);
        vendor = new Vendor(vendorId, "Acme", null, "acme@example.com", null, null,
                null, null, null, null);
    }

    @Test
    void createAssignsEmployeeManagerAndCalculatesAmountFromLineItems() {
        when(employeeRepository.findByIdAndRoleAndActiveTrue(employeeId, EmployeeRole.EMPLOYEE))
                .thenReturn(Optional.of(employee));
        when(employeeRepository.findByIdAndRoleAndActiveTrue(managerId, EmployeeRole.MANAGER))
                .thenReturn(Optional.of(manager));
        when(vendorRepository.findById(vendorId)).thenReturn(Optional.of(vendor));
        when(purchaseRequestRepository.nextRequestNumber()).thenReturn(7L);
        when(purchaseRequestRepository.saveAndFlush(any(PurchaseRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = purchaseRequestService.create(employeeId, validRequest());

        assertEquals(employeeId, response.requestedById());
        assertEquals(managerId, response.assignedManagerId());
        assertEquals(vendorId, response.vendorId());
        assertEquals("PR-%d-000007".formatted(java.time.Year.now(java.time.Clock.systemUTC()).getValue()),
                response.requestNumber());
        assertEquals(PurchaseRequestStatus.PENDING_APPROVAL, response.status());
        assertEquals(new BigDecimal("31.00"), response.estimatedAmount());
        assertEquals(2, response.items().size());
    }

    @Test
    void createRejectsEmployeeWithoutAssignedManager() {
        Employee employeeWithoutManager = new Employee(employeeId, "Alex", "alex@example.com", "hash", null);
        when(employeeRepository.findByIdAndRoleAndActiveTrue(employeeId, EmployeeRole.EMPLOYEE))
                .thenReturn(Optional.of(employeeWithoutManager));

        assertThrows(InvalidPurchaseRequestException.class,
                () -> purchaseRequestService.create(employeeId, validRequest()));
        verify(purchaseRequestRepository, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsLineAmountThatExceedsDatabasePrecision() {
        when(employeeRepository.findByIdAndRoleAndActiveTrue(employeeId, EmployeeRole.EMPLOYEE))
                .thenReturn(Optional.of(employee));
        when(employeeRepository.findByIdAndRoleAndActiveTrue(managerId, EmployeeRole.MANAGER))
                .thenReturn(Optional.of(manager));
        when(vendorRepository.findById(vendorId)).thenReturn(Optional.of(vendor));
        PurchaseRequestRequest oversized = new PurchaseRequestRequest("Large request", "Too expensive",
                LocalDate.now().plusDays(2), vendorId, List.of(new PurchaseRequestItemRequest("Equipment", null,
                new BigDecimal("2.00"), new BigDecimal("9999999999999.99"))));

        assertThrows(InvalidPurchaseRequestException.class,
                () -> purchaseRequestService.create(employeeId, oversized));
        verify(purchaseRequestRepository, never()).nextRequestNumber();
        verify(purchaseRequestRepository, never()).saveAndFlush(any());
    }

    @Test
    void employeeCannotReadAnotherEmployeesRequest() {
        UUID requestId = UUID.randomUUID();
        when(employeeRepository.findByIdAndRoleAndActiveTrue(employeeId, EmployeeRole.EMPLOYEE))
                .thenReturn(Optional.of(employee));
        when(purchaseRequestRepository.findByIdAndRequestedBy_Id(requestId, employeeId))
                .thenReturn(Optional.empty());

        assertThrows(PurchaseRequestNotFoundException.class,
                () -> purchaseRequestService.getById(employeeId, requestId));
        verify(purchaseRequestRepository, never()).findById(requestId);
    }

    @Test
    void cancelChangesOnlyPendingRequestAndBlocksFurtherChanges() {
        PurchaseRequest request = purchaseRequest();
        when(employeeRepository.findByIdAndRoleAndActiveTrue(employeeId, EmployeeRole.EMPLOYEE))
                .thenReturn(Optional.of(employee));
        when(purchaseRequestRepository.findByIdAndRequestedBy_Id(request.getId(), employeeId))
                .thenReturn(Optional.of(request));
        when(purchaseRequestRepository.saveAndFlush(request)).thenReturn(request);

        var response = purchaseRequestService.cancel(employeeId, request.getId());

        assertEquals(PurchaseRequestStatus.CANCELLED, response.status());
        assertThrows(PurchaseRequestStateException.class,
                () -> purchaseRequestService.cancel(employeeId, request.getId()));
        assertThrows(PurchaseRequestStateException.class,
                () -> purchaseRequestService.update(employeeId, request.getId(), validRequest()));
        verify(purchaseRequestRepository).saveAndFlush(request);
    }

    @Test
    void listReturnsPageMetadataAndScopesQueryToEmployee() {
        PurchaseRequest request = purchaseRequest();
        when(employeeRepository.findByIdAndRoleAndActiveTrue(employeeId, EmployeeRole.EMPLOYEE))
                .thenReturn(Optional.of(employee));
        when(purchaseRequestRepository.findAllByRequestedBy_Id(any(UUID.class), any()))
                .thenReturn(new PageImpl<>(List.of(request), org.springframework.data.domain.PageRequest.of(1, 5), 11));

        var response = purchaseRequestService.list(employeeId, 1, 5);

        assertEquals(1, response.page());
        assertEquals(5, response.size());
        assertEquals(11, response.totalElements());
        assertEquals(3, response.totalPages());
        assertEquals(false, response.last());
        verify(purchaseRequestRepository).findAllByRequestedBy_Id(org.mockito.ArgumentMatchers.eq(employeeId), any());
    }

    @Test
    void updateReplacesFieldsAndRecalculatesTotal() {
        PurchaseRequest request = purchaseRequest();
        when(employeeRepository.findByIdAndRoleAndActiveTrue(employeeId, EmployeeRole.EMPLOYEE))
                .thenReturn(Optional.of(employee));
        when(purchaseRequestRepository.findByIdAndRequestedBy_Id(request.getId(), employeeId))
                .thenReturn(Optional.of(request));
        when(vendorRepository.findById(vendorId)).thenReturn(Optional.of(vendor));
        when(purchaseRequestRepository.saveAndFlush(request)).thenReturn(request);

        var response = purchaseRequestService.update(employeeId, request.getId(), validRequest());

        assertEquals("Laptop accessories", response.title());
        assertEquals(new BigDecimal("31.00"), response.estimatedAmount());
        assertEquals(2, response.items().size());
    }

    @Test
    void searchValidatesPaginationAndDelegatesFilters() {
        PurchaseRequest request = purchaseRequest();
        when(purchaseRequestRepository.searchForProcurement(
                PurchaseRequestStatus.APPROVED, vendorId, true,
                org.springframework.data.domain.PageRequest.of(0, 10,
                        org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt")
                                .and(org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "id")))))
                .thenReturn(new PageImpl<>(List.of(request)));

        var page = purchaseRequestService.search(PurchaseRequestStatus.APPROVED, vendorId, true, 0, 10);

        assertEquals(1, page.content().size());
        assertEquals(request.getId(), page.content().getFirst().id());
        assertThrows(InvalidPurchaseRequestException.class,
                () -> purchaseRequestService.search(PurchaseRequestStatus.APPROVED, null, false, -1, 10));
        assertThrows(InvalidPurchaseRequestException.class,
                () -> purchaseRequestService.search(PurchaseRequestStatus.APPROVED, null, false, 0, 101));
    }

    private PurchaseRequest purchaseRequest() {
        return new PurchaseRequest(UUID.randomUUID(), "PR-2026-000001", employee, manager, vendor,
                "Old title", "Old justification", LocalDate.now(), List.of(
                new PurchaseRequest.PurchaseRequestItemData("Old item", null,
                        new BigDecimal("1.00"), new BigDecimal("1.00"))));
    }

    private PurchaseRequestRequest validRequest() {
        return new PurchaseRequestRequest("Laptop accessories", "Accessories for employee laptops",
                LocalDate.now().plusDays(5), vendorId, List.of(
                new PurchaseRequestItemRequest("Mouse", null, new BigDecimal("2.00"), new BigDecimal("10.00")),
                new PurchaseRequestItemRequest("Keyboard", "USB keyboard", new BigDecimal("1.00"),
                        new BigDecimal("11.00"))));
    }
}
