package com.procureflow.payment;

import static org.junit.jupiter.api.Assertions.*;

import com.procureflow.payment.dto.PaymentRequest;
import com.procureflow.invoice.InvoicePaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class PaymentPersistenceTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired PaymentService service;

    @Test void persistsSplitPaymentsUpdatesInvoiceAndReversalsRestoreBalance(){
        UUID finance=UUID.randomUUID(), requester=UUID.randomUUID(), manager=UUID.randomUUID();
        UUID vendor=UUID.randomUUID(), purchaseRequest=UUID.randomUUID(), po=UUID.randomUUID(), invoice=UUID.randomUUID();
        insertUser(finance,"FINANCE"); insertUser(requester,"EMPLOYEE"); insertUser(manager,"MANAGER");
        jdbc.update("INSERT INTO vendors(id,company_name,email) VALUES (?,?,?)",vendor,"Payment Vendor",vendor+"@test.invalid");
        jdbc.update("INSERT INTO purchase_requests(id,request_number,requested_by,assigned_manager_id,vendor_id,title,reason,required_date,status) VALUES (?,?,?,?,?,?,?,?,?)",
                purchaseRequest,"PR-PAY-"+purchaseRequest,requester,manager,vendor,"Goods","Required",LocalDate.now(),"APPROVED");
        jdbc.update("INSERT INTO purchase_orders(id,po_number,purchase_request_id,vendor_id,created_by,order_date,subtotal,tax_amount,total_amount,status) VALUES (?,?,?,?,?,?,?,?,?,?)",
                po,"PO-PAY-"+po,purchaseRequest,vendor,finance,LocalDate.now(),new BigDecimal("100.00"),BigDecimal.ZERO,new BigDecimal("100.00"),"SENT");
        jdbc.update("INSERT INTO invoices(id,invoice_number,purchase_order_id,vendor_id,invoice_date,invoice_amount,currency,file_reference,original_file_name,file_size_bytes,status) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                invoice,"INV-PAY-"+invoice,po,vendor,LocalDate.now(),new BigDecimal("100.00"),"INR","file.pdf","file.pdf",10,"VERIFIED");

        UUID first=service.record(finance,invoice,request("PAY-"+UUID.randomUUID(),"60.00")).id();
        assertEquals(InvoicePaymentStatus.PARTIALLY_PAID,service.summary(invoice).paymentStatus());
        service.record(finance,invoice,request("PAY-"+UUID.randomUUID(),"40.00"));
        assertEquals(InvoicePaymentStatus.PAID,service.summary(invoice).paymentStatus());
        service.changeStatus(finance,first,PaymentStatus.REVERSED,"Funds returned");
        var summary=service.summary(invoice);
        assertEquals(new BigDecimal("40.00"),summary.paidAmount());
        assertEquals(new BigDecimal("60.00"),summary.outstandingBalance());
        assertEquals(InvoicePaymentStatus.PARTIALLY_PAID,summary.paymentStatus());
        assertEquals(2,service.history(invoice).size());
        assertEquals(PaymentStatus.REVERSED,service.get(first).status());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM audit_events WHERE actor_id = ? AND entity_id = ?",
                Long.class, finance, first));
    }

    private PaymentRequest request(String reference,String amount){return new PaymentRequest(reference,LocalDate.now(),new BigDecimal(amount),PaymentMethod.UPI,null);}
    private void insertUser(UUID id,String role){jdbc.update("INSERT INTO users(id,full_name,email,password_hash,role,active) VALUES (?,?,?,?,?,TRUE)",id,role+" User",id+"@test.invalid","test",role);}
}
