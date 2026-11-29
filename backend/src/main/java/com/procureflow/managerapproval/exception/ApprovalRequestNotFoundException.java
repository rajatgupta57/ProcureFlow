package com.procureflow.managerapproval.exception;

import java.util.UUID;

public class ApprovalRequestNotFoundException extends RuntimeException {
    public ApprovalRequestNotFoundException(UUID id) { super("Purchase request not found: " + id); }
}
