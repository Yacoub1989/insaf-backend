
package mr.insaf.api;

import mr.insaf.service.AdminDashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;

    public AdminDashboardController(
            AdminDashboardService dashboardService) {

        this.dashboardService = dashboardService;
    }

    @GetMapping
    public AdminDashboardService.DashboardVue
    recupererDashboard() {

        return dashboardService.recupererDashboard();
    }
}
