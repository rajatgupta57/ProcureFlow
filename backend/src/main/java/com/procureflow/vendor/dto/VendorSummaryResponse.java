package com.procureflow.vendor.dto;

import com.procureflow.vendor.Vendor;
import java.util.UUID;

public record VendorSummaryResponse(UUID id, String companyName, String city, String state) {
    public static VendorSummaryResponse from(Vendor vendor) {
        return new VendorSummaryResponse(vendor.getId(), vendor.getCompanyName(), vendor.getCity(), vendor.getState());
    }
}
