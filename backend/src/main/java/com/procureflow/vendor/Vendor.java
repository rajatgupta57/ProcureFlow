package com.procureflow.vendor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "vendors")
public class Vendor {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;
    @Column(name = "company_name", nullable = false, length = 255)
    private String companyName;
    @Column(name = "contact_person", length = 150)
    private String contactPerson;
    @Column(name = "email", nullable = false, length = 255)
    private String email;
    @Column(name = "phone", length = 20)
    private String phone;
    @Column(name = "gstin", length = 15)
    private String gstin;
    @Column(name = "address", columnDefinition = "text")
    private String address;
    @Column(name = "city", length = 100)
    private String city;
    @Column(name = "state", length = 100)
    private String state;
    @Column(name = "pincode", length = 10)
    private String pincode;
    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Vendor() { }

    public Vendor(UUID id, String companyName, String contactPerson, String email, String phone,
                  String gstin, String address, String city, String state, String pincode) {
        this.id = id;
        updateDetails(companyName, contactPerson, email, phone, gstin, address, city, state, pincode);
    }

    public void updateDetails(String companyName, String contactPerson, String email, String phone,
                              String gstin, String address, String city, String state, String pincode) {
        this.companyName = companyName;
        this.contactPerson = contactPerson;
        this.email = email;
        this.phone = phone;
        this.gstin = gstin;
        this.address = address;
        this.city = city;
        this.state = state;
        this.pincode = pincode;
    }

    public void deactivate() { this.isActive = false; }

    public void activate() { this.isActive = true; }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }

    public UUID getId() { return id; }
    public String getCompanyName() { return companyName; }
    public String getContactPerson() { return contactPerson; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getGstin() { return gstin; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPincode() { return pincode; }
    public boolean isActive() { return isActive; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
