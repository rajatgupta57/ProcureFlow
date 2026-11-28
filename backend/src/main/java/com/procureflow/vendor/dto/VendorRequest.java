package com.procureflow.vendor.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VendorRequest(
        @NotBlank @Size(max = 255) String companyName,
        @Size(max = 150) String contactPerson,
        @NotBlank @Email @Size(max = 255) String email,
        @Pattern(regexp = "^$|^[+0-9() .-]{7,20}$", message = "must be a valid phone number") @Size(max = 20) String phone,
        @Pattern(regexp = "^$|^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z]Z[0-9A-Za-z]$", message = "must be a valid 15-character GSTIN")
        @Size(max = 15) String gstin,
        String address,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Pattern(regexp = "^$|^[A-Za-z0-9 -]{3,10}$", message = "must be a valid postal code") @Size(max = 10) String pincode
) { }
