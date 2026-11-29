package com.procureflow.purchaseorder.exception;

import java.util.UUID;

public class PurchaseOrderNotFoundException extends RuntimeException {
    public PurchaseOrderNotFoundException(UUID id) { super("Purchase order not found: " + id); }
    public PurchaseOrderNotFoundException(String number) { super("Purchase order not found: " + number); }
}
