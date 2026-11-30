package com.procureflow.payment;

import static org.junit.jupiter.api.Assertions.*;

import com.procureflow.payment.dto.PaymentRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class PaymentConcurrencyTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired PaymentService service;
    @Autowired PlatformTransactionManager transactionManager;

    @Test void concurrentPaymentsCannotOverpayInvoice() throws Exception {
        UUID finance=UUID.randomUUID(), requester=UUID.randomUUID(), manager=UUID.randomUUID();
        UUID vendor=UUID.randomUUID(), request=UUID.randomUUID(), po=UUID.randomUUID(), invoice=UUID.randomUUID();
        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            insertUser(finance,"FINANCE"); insertUser(requester,"EMPLOYEE"); insertUser(manager,"MANAGER");
            jdbc.update("INSERT INTO vendors(id,company_name,email) VALUES (?,?,?)",vendor,"Concurrent Vendor",vendor+"@test.invalid");
            jdbc.update("INSERT INTO purchase_requests(id,request_number,requested_by,assigned_manager_id,vendor_id,title,reason,required_date,status) VALUES (?,?,?,?,?,?,?,?,?)",
                    request,"PR-"+request,requester,manager,vendor,"Goods","Required",LocalDate.now(),"APPROVED");
            jdbc.update("INSERT INTO purchase_orders(id,po_number,purchase_request_id,vendor_id,created_by,order_date,subtotal,tax_amount,total_amount,status) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    po,"PO-"+po,request,vendor,finance,LocalDate.now(),new BigDecimal("100.00"),BigDecimal.ZERO,new BigDecimal("100.00"),"SENT");
            jdbc.update("INSERT INTO invoices(id,invoice_number,purchase_order_id,vendor_id,invoice_date,invoice_amount,currency,file_reference,original_file_name,file_size_bytes,status) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    invoice,"INV-"+invoice,po,vendor,LocalDate.now(),new BigDecimal("100.00"),"INR","f.pdf","f.pdf",10,"VERIFIED");
        });

        ExecutorService executor=Executors.newFixedThreadPool(2);
        CountDownLatch ready=new CountDownLatch(2), start=new CountDownLatch(1);
        try {
            Callable<Boolean> attempt=()->{ready.countDown();start.await();try {
                service.record(finance,invoice,new PaymentRequest("TXN-"+UUID.randomUUID(),LocalDate.now(),
                        new BigDecimal("60.00"),PaymentMethod.UPI,null)); return true;
            } catch(com.procureflow.payment.exception.PaymentRuleException expected){return false;}};
            Future<Boolean> first=executor.submit(attempt), second=executor.submit(attempt);
            assertTrue(ready.await(5,TimeUnit.SECONDS)); start.countDown();
            assertNotEquals(first.get(10,TimeUnit.SECONDS),second.get(10,TimeUnit.SECONDS));
            assertEquals(new BigDecimal("60.00"),service.summary(invoice).paidAmount());
        } finally {
            executor.shutdownNow();
            new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
                jdbc.update("DELETE FROM payments WHERE invoice_id=?",invoice); jdbc.update("DELETE FROM invoices WHERE id=?",invoice);
                jdbc.update("DELETE FROM purchase_orders WHERE id=?",po); jdbc.update("DELETE FROM purchase_requests WHERE id=?",request);
                jdbc.update("DELETE FROM vendors WHERE id=?",vendor); jdbc.update("DELETE FROM users WHERE id IN (?,?,?)",finance,requester,manager);
            });
        }
    }
    private void insertUser(UUID id,String role){jdbc.update("INSERT INTO users(id,full_name,email,password_hash,role,active) VALUES (?,?,?,?,?,TRUE)",id,role+" User",id+"@test.invalid","test",role);}
}
