package com.procureflow.audit;

import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class AuditExceptionHandler {
    @ExceptionHandler(AuditEventNotFoundException.class)
    public ResponseEntity<ProblemDetail> notFound(AuditEventNotFoundException ex) { return problem(HttpStatus.NOT_FOUND,"Audit Event Not Found",ex.getMessage()); }
    @ExceptionHandler(AuditAccessException.class)
    public ResponseEntity<ProblemDetail> forbidden(AuditAccessException ex) { return problem(HttpStatus.FORBIDDEN,"Audit Access Denied",ex.getMessage()); }
    @ExceptionHandler(AuditQueryException.class)
    public ResponseEntity<ProblemDetail> invalid(AuditQueryException ex) { return problem(HttpStatus.BAD_REQUEST,"Invalid Audit Query",ex.getMessage()); }
    private ResponseEntity<ProblemDetail> problem(HttpStatus status,String title,String message){
        ProblemDetail p=ProblemDetail.forStatusAndDetail(status,message);p.setTitle(title);p.setType(URI.create("https://api.procureflow.com/errors/audit"));p.setProperty("timestamp", Instant.now());return ResponseEntity.status(status).body(p);
    }
}
