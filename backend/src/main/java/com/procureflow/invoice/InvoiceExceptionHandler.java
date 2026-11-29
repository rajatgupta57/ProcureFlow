package com.procureflow.invoice;

import com.procureflow.invoice.exception.InvoiceNotFoundException;
import com.procureflow.invoice.exception.InvoiceFileNotFoundException;
import com.procureflow.invoice.exception.InvoiceRuleException;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class InvoiceExceptionHandler {
    @ExceptionHandler(InvoiceNotFoundException.class) public ResponseEntity<ProblemDetail> missing(InvoiceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Invoice Not Found", ex.getMessage(), "/errors/invoice-not-found");
    }
    @ExceptionHandler(InvoiceFileNotFoundException.class) public ResponseEntity<ProblemDetail> fileMissing(InvoiceFileNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Invoice File Not Found", ex.getMessage(), "/errors/invoice-file-not-found");
    }
    @ExceptionHandler(InvoiceRuleException.class) public ResponseEntity<ProblemDetail> invalid(InvoiceRuleException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Invoice Rule Violation", ex.getMessage(), "/errors/invoice-rule-violation");
    }
    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String message, String type) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setTitle(title); detail.setType(URI.create("https://api.procureflow.com" + type));
        detail.setProperty("timestamp", Instant.now());
        return ResponseEntity.status(status).body(detail);
    }
}
