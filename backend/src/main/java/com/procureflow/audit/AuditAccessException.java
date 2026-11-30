package com.procureflow.audit;

public class AuditAccessException extends RuntimeException { public AuditAccessException(){super("An active Auditor user is required");} }
