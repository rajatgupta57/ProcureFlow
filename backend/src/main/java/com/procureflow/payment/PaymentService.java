package com.procureflow.payment;

import com.procureflow.employee.*;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.invoice.*;
import com.procureflow.invoice.exception.InvoiceNotFoundException;
import com.procureflow.payment.dto.*;
import com.procureflow.payment.exception.*;
import java.math.*;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class PaymentService {
    private final PaymentRepository payments;
    private final InvoiceRepository invoices;
    private final EmployeeRepository employees;
    private final AuditService audit;
    public PaymentService(PaymentRepository payments, InvoiceRepository invoices, EmployeeRepository employees, AuditService audit) {
        this.payments=payments; this.invoices=invoices; this.employees=employees; this.audit=audit;
    }

    @Transactional
    public PaymentResponse record(UUID financeId, UUID invoiceId, PaymentRequest request) {
        Employee finance=finance(financeId);
        Invoice invoice=invoices.findByIdForUpdate(invoiceId).orElseThrow(()->new InvoiceNotFoundException(invoiceId));
        if(invoice.getStatus()!=InvoiceStatus.VERIFIED) throw new PaymentRuleException("Only verified invoices are eligible for payment");
        BigDecimal amount;
        try { amount=request.amount().setScale(2,RoundingMode.UNNECESSARY); }
        catch(ArithmeticException ex){throw new PaymentRuleException("Payment amount supports at most two decimal places",ex);}
        if(amount.precision()>15) throw new PaymentRuleException("Payment amount exceeds supported precision");
        BigDecimal paid=payments.totalRecorded(invoiceId);
        if(paid.add(amount).compareTo(invoice.getInvoiceAmount())>0) throw new PaymentRuleException("Payment would exceed the outstanding invoice balance");
        String reference=request.transactionReference().trim();
        if(reference.isBlank()) throw new PaymentRuleException("Transaction reference is required");
        Payment payment=new Payment(UUID.randomUUID(),invoice,reference,request.paymentDate(),amount,
                request.paymentMethod(),blankToNull(request.notes()),finance);
        try { payment=payments.saveAndFlush(payment); }
        catch(DataIntegrityViolationException ex) { throw new PaymentRuleException("Transaction reference already exists",ex); }
        refreshInvoiceStatus(invoice, paid.add(amount));
        audit.record(financeId, AuditAction.PAYMENT_RECORDED, "PAYMENT", payment.getId(),
                java.util.Map.of("invoiceId", invoiceId, "amount", amount, "paymentDate", payment.getPaymentDate().toString(), "method", payment.getPaymentMethod().name(), "status", payment.getStatus().name()));
        return PaymentResponse.from(payment);
    }

    @Transactional
    public PaymentResponse changeStatus(UUID financeId, UUID paymentId, PaymentStatus next, String reason) {
        Employee finance=finance(financeId);
        Payment payment=payments.findByIdForUpdate(paymentId).orElseThrow(()->new PaymentNotFoundException(paymentId));
        UUID invoiceId=payment.getInvoiceId();
        Invoice invoice=invoices.findByIdForUpdate(invoiceId).orElseThrow(()->new InvoiceNotFoundException(invoiceId));
        PaymentStatus previous = payment.getStatus();
        try { payment.changeStatus(next,reason.trim(),finance); }
        catch(IllegalStateException ex){throw new PaymentRuleException(ex.getMessage());}
        Payment saved=payments.saveAndFlush(payment);
        refreshInvoiceStatus(invoice,payments.totalRecorded(invoiceId));
        audit.record(financeId, AuditAction.PAYMENT_STATUS_CHANGED, "PAYMENT", paymentId,
                java.util.Map.of("previousStatus", previous.name(), "newStatus", saved.getStatus().name(), "reason", reason.trim(), "invoiceId", invoiceId));
        return PaymentResponse.from(saved);
    }

    public PaymentResponse get(UUID id){return PaymentResponse.from(payments.findById(id).orElseThrow(()->new PaymentNotFoundException(id)));}
    public PaymentPageResponse list(UUID invoiceId,UUID vendorId,PaymentStatus status,LocalDate from,LocalDate to,int page,int size){
        validatePaging(page,size); if(from!=null&&to!=null&&from.isAfter(to)) throw new PaymentRuleException("Start date cannot be after end date");
        Page<Payment> result=payments.search(invoiceId,vendorId,status,from,to,PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"createdAt")));
        return new PaymentPageResponse(result.getContent().stream().map(PaymentResponse::from).toList(),result.getNumber(),result.getSize(),result.getTotalElements(),result.getTotalPages(),result.isLast());
    }
    public java.util.List<PaymentResponse> history(UUID invoiceId){
        if(!invoices.existsById(invoiceId)) throw new InvoiceNotFoundException(invoiceId);
        return payments.history(invoiceId).stream().map(PaymentResponse::from).toList();
    }
    public InvoicePaymentSummary summary(UUID invoiceId){
        Invoice invoice=invoices.findById(invoiceId).orElseThrow(()->new InvoiceNotFoundException(invoiceId));
        BigDecimal paid=payments.totalRecorded(invoiceId); BigDecimal balance=invoice.getInvoiceAmount().subtract(paid).max(BigDecimal.ZERO);
        return new InvoicePaymentSummary(invoiceId,invoice.getInvoiceAmount(),paid,balance,"INR",invoice.getPaymentStatus());
    }
    private void refreshInvoiceStatus(Invoice invoice,BigDecimal paid){
        InvoicePaymentStatus status=paid.signum()==0?InvoicePaymentStatus.PENDING:
                paid.compareTo(invoice.getInvoiceAmount())>=0?InvoicePaymentStatus.PAID:InvoicePaymentStatus.PARTIALLY_PAID;
        invoice.updatePaymentStatus(status);
    }
    private Employee finance(UUID id){return employees.findByIdAndRoleAndActiveTrue(id,EmployeeRole.FINANCE)
            .orElseThrow(()->new PaymentRuleException("An active Finance user is required"));}
    private String blankToNull(String value){return value==null||value.isBlank()?null:value.trim();}
    private void validatePaging(int page,int size){if(page<0||size<1||size>100)throw new PaymentRuleException("Page must be >= 0 and size must be between 1 and 100");}
}
