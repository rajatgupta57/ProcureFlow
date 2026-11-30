package com.procureflow.payment;

import com.procureflow.payment.dto.*;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.procureflow.auth.AuthPrincipal;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentService service;
    public PaymentController(PaymentService service){this.service=service;}
    @PostMapping("/invoices/{invoiceId}") @PreAuthorize("hasRole('FINANCE')")
    public ResponseEntity<PaymentResponse> record(@AuthenticationPrincipal AuthPrincipal actor,@PathVariable UUID invoiceId,@Valid @RequestBody PaymentRequest request){
        PaymentResponse result=service.record(actor.id(),invoiceId,request);
        return ResponseEntity.created(URI.create("/api/v1/payments/"+result.id())).body(result);
    }
    @GetMapping("/{id}") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public PaymentResponse get(@PathVariable UUID id){return service.get(id);}
    @GetMapping @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public PaymentPageResponse list(@RequestParam(required=false) UUID invoiceId,@RequestParam(required=false) UUID vendorId,
            @RequestParam(required=false) PaymentStatus status,@RequestParam(required=false) LocalDate fromDate,
            @RequestParam(required=false) LocalDate toDate,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return service.list(invoiceId,vendorId,status,fromDate,toDate,page,size);
    }
    @GetMapping("/invoices/{invoiceId}/history") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public List<PaymentResponse> history(@PathVariable UUID invoiceId){return service.history(invoiceId);}
    @GetMapping("/invoices/{invoiceId}/summary") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public InvoicePaymentSummary summary(@PathVariable UUID invoiceId){return service.summary(invoiceId);}
    @PatchMapping("/{paymentId}/status") @PreAuthorize("hasRole('FINANCE')")
    public PaymentResponse status(@AuthenticationPrincipal AuthPrincipal actor,@PathVariable UUID paymentId,@Valid @RequestBody PaymentStatusRequest request){
        if(request.status()==PaymentStatus.RECORDED) throw new com.procureflow.payment.exception.PaymentRuleException("Status can only be changed to FAILED or REVERSED");
        return service.changeStatus(actor.id(),paymentId,request.status(),request.reason());
    }
}
