package com.procureflow.purchaseorder;

import com.procureflow.purchaseorder.dto.PurchaseOrderPageResponse;
import com.procureflow.purchaseorder.dto.PurchaseOrderRequest;
import com.procureflow.purchaseorder.dto.PurchaseOrderResponse;
import com.procureflow.purchaseorder.dto.PurchaseOrderStatusRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchase-orders")
public class PurchaseOrderController {
    private final PurchaseOrderService service;

    public PurchaseOrderController(PurchaseOrderService service) { this.service = service; }

    @PostMapping("/finance/{financeUserId}")
    public ResponseEntity<PurchaseOrderResponse> create(@PathVariable UUID financeUserId,
            @Valid @RequestBody PurchaseOrderRequest request) {
        PurchaseOrderResponse response = service.create(financeUserId, request);
        return ResponseEntity.created(URI.create("/api/v1/purchase-orders/" + response.id())).body(response);
    }

    @GetMapping
    public PurchaseOrderPageResponse list(
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) UUID vendorId,
            @RequestParam(required = false) UUID purchaseRequestId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(status, vendorId, purchaseRequestId, page, size);
    }

    @GetMapping("/{id}")
    public PurchaseOrderResponse getById(@PathVariable UUID id) { return service.getById(id); }

    @GetMapping("/number/{poNumber}")
    public PurchaseOrderResponse getByNumber(@PathVariable String poNumber) {
        return service.getByNumber(poNumber);
    }

    @PatchMapping("/finance/{financeUserId}/{id}/status")
    public PurchaseOrderResponse updateStatus(@PathVariable UUID financeUserId, @PathVariable UUID id,
            @Valid @RequestBody PurchaseOrderStatusRequest request) {
        return service.updateStatus(financeUserId, id, request.status());
    }
}
