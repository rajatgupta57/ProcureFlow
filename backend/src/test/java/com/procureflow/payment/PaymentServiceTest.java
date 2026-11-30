package com.procureflow.payment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.procureflow.employee.*;
import com.procureflow.audit.AuditService;
import com.procureflow.invoice.*;
import com.procureflow.invoice.exception.InvoiceNotFoundException;
import com.procureflow.payment.dto.PaymentRequest;
import com.procureflow.payment.exception.PaymentRuleException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentServiceTest {
    private PaymentRepository payments;
    private InvoiceRepository invoices;
    private EmployeeRepository employees;
    private PaymentService service;
    private final UUID financeId=UUID.randomUUID(), invoiceId=UUID.randomUUID(), vendorId=UUID.randomUUID();
    private Invoice invoice;
    private Employee finance;

    @BeforeEach void setup(){
        payments=mock(PaymentRepository.class); invoices=mock(InvoiceRepository.class); employees=mock(EmployeeRepository.class);
        service=new PaymentService(payments,invoices,employees,mock(AuditService.class));
        invoice=mock(Invoice.class); finance=mock(Employee.class);
        when(employees.findByIdAndRoleAndActiveTrue(financeId,EmployeeRole.FINANCE)).thenReturn(Optional.of(finance));
        when(invoices.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(invoice));
        when(invoice.getId()).thenReturn(invoiceId); when(invoice.getVendorId()).thenReturn(vendorId);
        when(invoice.getStatus()).thenReturn(InvoiceStatus.VERIFIED); when(invoice.getInvoiceAmount()).thenReturn(new BigDecimal("100.00"));
        when(payments.totalRecorded(invoiceId)).thenReturn(BigDecimal.ZERO);
        when(payments.saveAndFlush(any())).thenAnswer(call->call.getArgument(0));
    }

    @Test void recordsPaymentAndSetsPartialPaymentStatus(){
        var response=service.record(financeId,invoiceId,request("TXN-1","35.00"));
        assertEquals(new BigDecimal("35.00"),response.amount()); assertEquals(PaymentStatus.RECORDED,response.status());
        verify(invoice).updatePaymentStatus(InvoicePaymentStatus.PARTIALLY_PAID);
    }
    @Test void allowsMultiplePaymentsToSettleInvoice(){
        when(payments.totalRecorded(invoiceId)).thenReturn(new BigDecimal("60.00"));
        service.record(financeId,invoiceId,request("TXN-2","40.00"));
        verify(invoice).updatePaymentStatus(InvoicePaymentStatus.PAID);
    }
    @Test void preventsOverpaymentBeforeInsert(){
        when(payments.totalRecorded(invoiceId)).thenReturn(new BigDecimal("80.00"));
        assertThrows(PaymentRuleException.class,()->service.record(financeId,invoiceId,request("TXN-3","20.01")));
        verify(payments,never()).saveAndFlush(any());
    }
    @Test void refusesPaymentBeforeInvoiceVerified(){
        when(invoice.getStatus()).thenReturn(InvoiceStatus.UNDER_REVIEW);
        assertThrows(PaymentRuleException.class,()->service.record(financeId,invoiceId,request("TXN-4","10.00")));
    }
    @Test void rejectsUnknownInvoiceAndInactiveOrNonFinanceUser(){
        when(invoices.findByIdForUpdate(invoiceId)).thenReturn(Optional.empty());
        assertThrows(InvoiceNotFoundException.class,()->service.record(financeId,invoiceId,request("TXN-5","1.00")));
        when(employees.findByIdAndRoleAndActiveTrue(financeId,EmployeeRole.FINANCE)).thenReturn(Optional.empty());
        assertThrows(PaymentRuleException.class,()->service.record(financeId,invoiceId,request("TXN-6","1.00")));
    }
    @Test void statusChangesRequireReasonableRecordedToFailedOrReversedTransition(){
        Payment payment=new Payment(UUID.randomUUID(),invoice,"TXN-7",LocalDate.now(),new BigDecimal("10.00"),PaymentMethod.UPI,null,finance);
        payment.changeStatus(PaymentStatus.REVERSED,"Bank returned funds",finance);
        assertEquals(PaymentStatus.REVERSED,payment.getStatus()); assertEquals("Bank returned funds",payment.getStatusReason());
        assertNotNull(payment.getStatusChangedAt());
        assertThrows(IllegalStateException.class,()->payment.changeStatus(PaymentStatus.FAILED,"duplicate",finance));
        assertThrows(IllegalStateException.class,()->payment.changeStatus(PaymentStatus.RECORDED,"",finance));
    }
    @Test void searchBoundsAndDateValidationAreEnforced(){
        assertThrows(PaymentRuleException.class,()->service.list(null,null,null,LocalDate.now(),LocalDate.now().minusDays(1),0,20));
        assertThrows(PaymentRuleException.class,()->service.list(null,null,null,null,null,0,101));
    }
    private PaymentRequest request(String ref,String amount){return new PaymentRequest(ref,LocalDate.now(),new BigDecimal(amount),PaymentMethod.BANK_TRANSFER,null);}
}
