package kursach.server.web;

import kursach.server.dto.Dtos;
import kursach.server.service.AnalyticsQueryService;
import kursach.server.service.Support;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final AnalyticsQueryService analyticsQueryService;

    public AnalyticsController(AnalyticsQueryService analyticsQueryService) {
        this.analyticsQueryService = analyticsQueryService;
    }

    @GetMapping("/dashboard")
    public Dtos.DashboardResponse dashboard(@RequestParam(required = false) Instant from,
                                            @RequestParam(required = false) Instant to,
                                            @RequestParam(required = false) String processId) {
        return analyticsQueryService.dashboard(from, to, Support.uuid(processId, "процесс"));
    }

    @GetMapping("/compare")
    public List<Dtos.MetricSeries> compare(@RequestParam List<String> metricId,
                                           @RequestParam(required = false) Instant from,
                                           @RequestParam(required = false) Instant to,
                                           @RequestParam(required = false) Integer step) {
        return analyticsQueryService.compare(metricId.stream().map(id -> Support.uuid(id, "показатель")).toList(), from, to, step);
    }

    @GetMapping("/jobs/{id}")
    public Dtos.JobResponse job(@PathVariable String id) {
        return analyticsQueryService.job(Support.uuid(id, "задание"));
    }
}
