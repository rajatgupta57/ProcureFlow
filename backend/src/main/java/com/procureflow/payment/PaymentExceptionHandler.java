package com.procureflow.payment;

import com.procureflow.payment.exception.*;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class PaymentExceptionHandler {
    @ExceptionHandler(PaymentNotFoundException.class) public ResponseEntity<ProblemDetail> missing(PaymentNotFoundException ex){return problem(HttpStatus.NOT_FOUND,"Payment Not Found",ex.getMessage());}
    @ExceptionHandler(PaymentRuleException.class) public ResponseEntity<ProblemDetail> invalid(PaymentRuleException ex){return problem(HttpStatus.BAD_REQUEST,"Payment Rule Violation",ex.getMessage());}
    private ResponseEntity<ProblemDetail> problem(HttpStatus status,String title,String message){ProblemDetail p=ProblemDetail.forStatusAndDetail(status,message);p.setTitle(title);p.setType(URI.create("https://api.procureflow.com/errors/payment"));p.setProperty("timestamp",Instant.now());return ResponseEntity.status(status).body(p);}
}
