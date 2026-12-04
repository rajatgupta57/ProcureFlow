package com.procureflow.dashboard.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record DiscrepancySummary(
        long openCount,
        long agingOpenCount,
        long resolvedInPeriodCount,
        Map<String, Long> openByType,
        List<RecentDiscrepancyAlert> recentOpen
) {
    public record RecentDiscrepancyAlert(
            UUID discrepancyId,
            UUID invoiceId,
            String invoiceNumber,
            String vendorName,
            String discrepancyType,
            String description,
            Instant createdAt
    ) { }
}
