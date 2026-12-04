package com.procureflow.employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class Employee {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;
    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;
    @Column(name = "email", nullable = false, length = 150)
    private String email;
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 30)
    private EmployeeRole role;
    @Column(name = "manager_id")
    private UUID managerId;
    @Column(name = "active", nullable = false)
    private boolean active = true;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Employee() { }

    public Employee(UUID id, String fullName, String email, String passwordHash, UUID managerId) {
        this(id, fullName, email, passwordHash, EmployeeRole.EMPLOYEE, managerId);
    }

    public Employee(UUID id, String fullName, String email, String passwordHash, EmployeeRole role, UUID managerId) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role == null ? EmployeeRole.EMPLOYEE : role;
        this.managerId = managerId;
    }

    public void updateDetails(String fullName, String email, UUID managerId) {
        this.fullName = fullName;
        this.email = email;
        this.managerId = managerId;
    }

    public void changeRole(EmployeeRole role) {
        if (role == null) throw new IllegalArgumentException("role must not be null");
        this.role = role;
    }

    public void deactivate() { this.active = false; }

    public void activate() { this.active = true; }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public EmployeeRole getRole() { return role; }
    public UUID getManagerId() { return managerId; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
