package com.procureflow.vendor.dto;

import com.procureflow.vendor.Vendor;
import java.time.LocalDateTime;
import java.util.UUID;

public record VendorResponse(UUID id, String companyName, String contactPerson, String email,
        String phone, String gstin, String address, String city, String state, String pincode,
        boolean isActive, LocalDateTime createdAt, LocalDateTime updatedAt) {
    public static VendorResponse from(Vendor vendor) {
        return new VendorResponse(vendor.getId(), vendor.getCompanyName(), vendor.getContactPerson(),
                vendor.getEmail(), vendor.getPhone(), vendor.getGstin(), vendor.getAddress(),
                vendor.getCity(), vendor.getState(), vendor.getPincode(), vendor.isActive(),
                vendor.getCreatedAt(), vendor.getUpdatedAt());
    }
}
