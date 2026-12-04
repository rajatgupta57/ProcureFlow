package com.procureflow.purchaseorder;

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
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestItem;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.purchaserequest.exception.PurchaseRequestNotFoundException;
import com.procureflow.purchaseorder.dto.PurchaseOrderItemRequest;
import com.procureflow.purchaseorder.dto.PurchaseOrderRequest;
import com.procureflow.purchaseorder.exception.InvalidPurchaseOrderException;
import com.procureflow.purchaseorder.exception.PurchaseOrderNotFoundException;
import com.procureflow.purchaseorder.exception.PurchaseOrderStateException;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import com.procureflow.vendor.exception.VendorNotFoundException;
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
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderServiceTest {
    @Mock private PurchaseOrderRepository orderRepository;
    @Mock private PurchaseRequestRepository requestRepository;
    @Mock private VendorRepository vendorRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private AuditService audit;
    @InjectMocks private PurchaseOrderService service;
    private UUID financeId;
    private UUID requestId;
    private UUID vendorId;
    private Employee finance;
    private PurchaseRequest approvedRequest;
    private Vendor vendor;
    private UUID requestItemId;

    @BeforeEach
    void setUp() {
        financeId = UUID.randomUUID();
        requestId = UUID.randomUUID();
        vendorId = UUID.randomUUID();
        finance = org.mockito.Mockito.mock(Employee.class);
        org.mockito.Mockito.lenient().when(finance.getId()).thenReturn(financeId);
        Employee requester = new Employee(UUID.randomUUID(), "Employee", "employee@example.com", "hash", UUID.randomUUID());
        Employee manager = new Employee(requester.getManagerId(), "Manager", "manager@example.com", "hash", null);
        vendor = new Vendor(vendorId, "Supplier", null, "supplier@example.com", null,
                null, null, null, null, null);
        approvedRequest = new PurchaseRequest(requestId, "PR-2026-000021", requester, manager, vendor,
                "Workstations", "Team equipment", LocalDate.now().plusDays(10), List.of(
                new PurchaseRequest.PurchaseRequestItemData("Laptop", "Business laptop",
                        new BigDecimal("2.00"), new BigDecimal("500.00"))));
        approvedRequest.approve();
        requestItemId = approvedRequest.getItems().getFirst().getId();
    }

    @Test
    void createsPurchaseOrderFromApprovedRequestAndCalculatesAmounts() {
        stubCreateInputs();
        when(orderRepository.nextPurchaseOrderNumber()).thenReturn(8L);
        when(orderRepository.saveAndFlush(any(PurchaseOrder.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(financeId, validRequest());

        assertEquals("PO-%d-000008".formatted(java.time.Year.now(java.time.Clock.systemUTC()).getValue()),
                response.poNumber());
        assertEquals(PurchaseOrderStatus.CREATED, response.status());
        assertEquals(new BigDecimal("1000.00"), response.subtotal());
        assertEquals(new BigDecimal("180.00"), response.taxAmount());
        assertEquals(new BigDecimal("1180.00"), response.totalAmount());
        assertEquals(1, response.items().size());
        assertEquals(new BigDecimal("2.00"), response.items().getFirst().quantity());
    }

    @Test
    void rejectsUnapprovedRequestAndDuplicateOrder() {
        approvedRequest.cancel();
        stubCreateInputs();
        assertThrows(PurchaseOrderStateException.class, () -> service.create(financeId, validRequest()));
        verify(orderRepository, never()).saveAndFlush(any());

        approvedRequest.approve();
        when(orderRepository.existsByPurchaseRequest_IdAndStatusNot(requestId, PurchaseOrderStatus.CANCELLED))
                .thenReturn(true);
        assertThrows(PurchaseOrderStateException.class, () -> service.create(financeId, validRequest()));
        verify(orderRepository, never()).nextPurchaseOrderNumber();
    }

    @Test
    void rejectsMissingPurchaseRequestAndVendor() {
        when(employeeRepository.findByIdAndRoleAndActiveTrue(financeId, EmployeeRole.FINANCE))
                .thenReturn(Optional.of(finance));
        when(requestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.empty());
        assertThrows(PurchaseRequestNotFoundException.class, () -> service.create(financeId, validRequest()));

        stubRequest();
        when(orderRepository.existsByPurchaseRequest_IdAndStatusNot(requestId, PurchaseOrderStatus.CANCELLED))
                .thenReturn(false);
        when(vendorRepository.findById(vendorId)).thenReturn(Optional.empty());
        assertThrows(VendorNotFoundException.class, () -> service.create(financeId, validRequest()));
    }

    @Test
    void rejectsInactiveVendorAndInvalidFinanceUser() {
        stubRequest();
        when(orderRepository.existsByPurchaseRequest_IdAndStatusNot(requestId, PurchaseOrderStatus.CANCELLED))
                .thenReturn(false);
        Vendor inactiveVendor = new Vendor(UUID.randomUUID(), "Inactive", null,
                "inactive@example.com", null, null, null, null, null, null);
        inactiveVendor.deactivate();
        when(vendorRepository.findById(vendorId)).thenReturn(Optional.of(inactiveVendor));
        assertThrows(InvalidPurchaseOrderException.class, () -> service.create(financeId, validRequest()));

        when(employeeRepository.findByIdAndRoleAndActiveTrue(financeId, EmployeeRole.FINANCE))
                .thenReturn(Optional.empty());
        assertThrows(EmployeeNotFoundException.class, () -> service.create(financeId, validRequest()));
    }

    @Test
    void rejectsItemsNotMatchingApprovedRequest() {
        stubCreateInputs();
        PurchaseOrderRequest invalid = new PurchaseOrderRequest(requestId, vendorId, LocalDate.now(), List.of(
                new PurchaseOrderItemRequest(UUID.randomUUID(), BigDecimal.TEN, BigDecimal.ZERO)));
        assertThrows(InvalidPurchaseOrderException.class, () -> service.create(financeId, invalid));
        verify(orderRepository, never()).saveAndFlush(any());
    }

    @Test
    void retrievalListingAndInvalidTransitionsAreHandled() {
        PurchaseOrder order = new PurchaseOrder(UUID.randomUUID(), "PO-2026-000001", approvedRequest, vendor,
                finance, LocalDate.now(), List.of(new PurchaseOrder.PurchaseOrderItemData("Laptop", null,
                new BigDecimal("2.00"), new BigDecimal("500.00"), new BigDecimal("18.00"),
                new BigDecimal("180.00"), new BigDecimal("1180.00"))), new BigDecimal("1000.00"),
                new BigDecimal("180.00"), new BigDecimal("1180.00"));
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        when(orderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(orderRepository.findByPoNumber(order.getPoNumber())).thenReturn(Optional.of(order));
        when(orderRepository.search(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(order), PageRequest.of(0, 10), 1));
        assertEquals(order.getId(), service.getById(order.getId()).id());
        assertEquals(order.getPoNumber(), service.getByNumber(order.getPoNumber()).poNumber());
        assertEquals(1, service.list(null, vendorId, null, 0, 10).totalElements());

        assertThrows(PurchaseOrderNotFoundException.class, () -> service.getById(UUID.randomUUID()));
        assertThrows(PurchaseOrderNotFoundException.class, () -> service.getByNumber("PO-NOT-FOUND"));
        assertThrows(InvalidPurchaseOrderException.class, () -> service.list(null, null, null, -1, 10));

        when(employeeRepository.findByIdAndRoleAndActiveTrue(financeId, EmployeeRole.FINANCE))
                .thenReturn(Optional.of(finance));
        assertThrows(PurchaseOrderStateException.class,
                () -> service.updateStatus(financeId, order.getId(), PurchaseOrderStatus.COMPLETED));
        assertEquals(PurchaseOrderStatus.CREATED, order.getStatus());
    }

    private void stubCreateInputs() {
        stubRequest();
        org.mockito.Mockito.lenient()
                .when(orderRepository.existsByPurchaseRequest_IdAndStatusNot(requestId, PurchaseOrderStatus.CANCELLED))
                .thenReturn(false);
        org.mockito.Mockito.lenient().when(vendorRepository.findById(vendorId)).thenReturn(Optional.of(vendor));
    }

    private void stubRequest() {
        when(employeeRepository.findByIdAndRoleAndActiveTrue(financeId, EmployeeRole.FINANCE))
                .thenReturn(Optional.of(finance));
        when(requestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(approvedRequest));
    }

    private PurchaseOrderRequest validRequest() {
        return new PurchaseOrderRequest(requestId, vendorId, LocalDate.now(), List.of(
                new PurchaseOrderItemRequest(requestItemId, new BigDecimal("500.00"),
                        new BigDecimal("18.00"))));
    }
}
