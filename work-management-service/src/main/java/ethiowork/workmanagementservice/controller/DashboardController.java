package ethiowork.workmanagementservice.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.workmanagementservice.dto.AdminDashboardResponse;
import ethiowork.workmanagementservice.dto.EmployeeDashboardResponse;
import ethiowork.workmanagementservice.dto.ManagerDashboardResponse;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.DashboardService;

/**
 * Role-specific dashboards (FR-RP-01 to FR-RP-03).
 * Note: FR-RP-04 (weekly summary report) is unapproved and intentionally NOT implemented.
 */
@RestController
@RequestMapping("/api/dashboards")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/admin")
    public AdminDashboardResponse getAdminDashboard(@AuthenticationPrincipal Jwt jwt) {
        return dashboardService.getAdminDashboard(AuthUser.from(jwt));
    }

    @GetMapping("/manager")
    public ManagerDashboardResponse getManagerDashboard(@AuthenticationPrincipal Jwt jwt) {
        return dashboardService.getManagerDashboard(AuthUser.from(jwt));
    }

    @GetMapping("/employee")
    public EmployeeDashboardResponse getEmployeeDashboard(@AuthenticationPrincipal Jwt jwt) {
        return dashboardService.getEmployeeDashboard(AuthUser.from(jwt));
    }
}
