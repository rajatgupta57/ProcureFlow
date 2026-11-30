package com.procureflow.payment;

import com.procureflow.payment.dto.*;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentService service;
    public PaymentController(PaymentService service){this.service=service;}
    @PostMapping("/finance/{financeUserId}/invoices/{invoiceId}")
    public ResponseEntity<PaymentResponse> record(@PathVariable UUID financeUserId,@PathVariable UUID invoiceId,@Valid @RequestBody PaymentRequest request){
        PaymentResponse result=service.record(financeUserId,invoiceId,request);
        return ResponseEntity.created(URI.create("/api/v1/payments/"+result.id())).body(result);
    }
    @GetMapping("/{id}") public PaymentResponse get(@PathVariable UUID id){return service.get(id);}
    @GetMapping public PaymentPageResponse list(@RequestParam(required=false) UUID invoiceId,@RequestParam(required=false) UUID vendorId,
            @RequestParam(required=false) PaymentStatus status,@RequestParam(required=false) LocalDate fromDate,
            @RequestParam(required=false) LocalDate toDate,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return service.list(invoiceId,vendorId,status,fromDate,toDate,page,size);
    }
    @GetMapping("/invoices/{invoiceId}/history") public List<PaymentResponse> history(@PathVariable UUID invoiceId){return service.history(invoiceId);}
    @GetMapping("/invoices/{invoiceId}/summary") public InvoicePaymentSummary summary(@PathVariable UUID invoiceId){return service.summary(invoiceId);}
    @PatchMapping("/finance/{financeUserId}/{paymentId}/status")
    public PaymentResponse status(@PathVariable UUID financeUserId,@PathVariable UUID paymentId,@Valid @RequestBody PaymentStatusRequest request){
        if(request.status()==PaymentStatus.RECORDED) throw new com.procureflow.payment.exception.PaymentRuleException("Status can only be changed to FAILED or REVERSED");
        return service.changeStatus(financeUserId,paymentId,request.status(),request.reason());
    }
}
