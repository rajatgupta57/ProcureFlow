package com.procureflow.auth;

import java.util.UUID;

public record AuthPrincipal(UUID id, String email, String role) { }
