package com.procureflow.dashboard;

import com.procureflow.auth.AuthPrincipal;
import com.procureflow.dashboard.dto.AdminDashboardResponse;
import com.procureflow.dashboard.dto.AuditorDashboardResponse;
import com.procureflow.dashboard.dto.EmployeeDashboardResponse;
import com.procureflow.dashboard.dto.FinanceDashboardResponse;
import com.procureflow.dashboard.dto.ManagerDashboardResponse;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/employee")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public EmployeeDashboardResponse employee(
            @AuthenticationPrincipal AuthPrincipal actor,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "5") int recentLimit) {
        return service.getEmployeeDashboard(actor.id(), fromDate, toDate, recentLimit);
    }

    @GetMapping("/manager")
    @PreAuthorize("hasRole('MANAGER')")
    public ManagerDashboardResponse manager(
            @AuthenticationPrincipal AuthPrincipal actor,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "5") int recentLimit) {
        return service.getManagerDashboard(actor.id(), fromDate, toDate, recentLimit);
    }

    @GetMapping("/finance")
    @PreAuthorize("hasRole('FINANCE')")
    public FinanceDashboardResponse finance(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "5") int recentLimit) {
        return service.getFinanceDashboard(fromDate, toDate, recentLimit);
    }

    @GetMapping("/auditor")
    @PreAuthorize("hasRole('AUDITOR')")
    public AuditorDashboardResponse auditor(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "10") int recentLimit) {
        return service.getAuditorDashboard(fromDate, toDate, recentLimit);
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminDashboardResponse admin(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "10") int recentLimit) {
        return service.getAdminDashboard(fromDate, toDate, recentLimit);
    }
}
