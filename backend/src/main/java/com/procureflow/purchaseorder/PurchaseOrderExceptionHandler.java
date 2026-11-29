package com.procureflow.purchaseorder;

import com.procureflow.purchaseorder.exception.InvalidPurchaseOrderException;
import com.procureflow.purchaseorder.exception.PurchaseOrderNotFoundException;
import com.procureflow.purchaseorder.exception.PurchaseOrderStateException;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class PurchaseOrderExceptionHandler {
    @ExceptionHandler(PurchaseOrderNotFoundException.class)
    public ResponseEntity<ProblemDetail> notFound(PurchaseOrderNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Purchase Order Not Found", exception.getMessage(),
                "/errors/purchase-order-not-found");
    }

    @ExceptionHandler(PurchaseOrderStateException.class)
    public ResponseEntity<ProblemDetail> stateConflict(PurchaseOrderStateException exception) {
        return problem(HttpStatus.CONFLICT, "Purchase Order State Conflict", exception.getMessage(),
                "/errors/purchase-order-state-conflict");
    }

    @ExceptionHandler(InvalidPurchaseOrderException.class)
    public ResponseEntity<ProblemDetail> invalid(InvalidPurchaseOrderException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid Purchase Order", exception.getMessage(),
                "/errors/invalid-purchase-order");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String message, String path) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setType(URI.create("https://api.procureflow.com" + path));
        detail.setTitle(title);
        detail.setProperty("timestamp", Instant.now());
        return ResponseEntity.status(status).body(detail);
    }
}
