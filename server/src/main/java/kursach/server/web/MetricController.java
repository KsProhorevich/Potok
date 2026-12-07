package kursach.server.web;

import jakarta.validation.Valid;
import kursach.server.dto.Dtos;
import kursach.server.service.AnalyticsQueryService;
import kursach.server.service.AnalysisOrchestrator;
import kursach.server.service.CurrentUserService;
import kursach.server.service.EventQueryService;
import kursach.server.service.MetricService;
import kursach.server.service.Support;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/metrics")
public class MetricController {
    private final MetricService metricService;
    private final AnalyticsQueryService analyticsQueryService;
    private final EventQueryService eventQueryService;
    private final AnalysisOrchestrator orchestrator;
    private final CurrentUserService currentUserService;

    public MetricController(MetricService metricService, AnalyticsQueryService analyticsQueryService,
                            EventQueryService eventQueryService, AnalysisOrchestrator orchestrator,
                            CurrentUserService currentUserService) {
        this.metricService = metricService;
        this.analyticsQueryService = analyticsQueryService;
        this.eventQueryService = eventQueryService;
        this.orchestrator = orchestrator;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public List<Dtos.MetricResponse> list(@RequestParam(required = false) String processId) {
        return metricService.list(Support.uuid(processId, "процесс"));
    }

    @GetMapping("/{id}")
    public Dtos.MetricResponse get(@PathVariable String id) {
        return metricService.get(Support.uuid(id, "показатель"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Dtos.MetricResponse create(@Valid @RequestBody Dtos.MetricRequest request) {
        return metricService.create(request);
    }

    @PutMapping("/{id}")
    public Dtos.MetricResponse update(@PathVariable String id, @Valid @RequestBody Dtos.MetricUpdateRequest request) {
        return metricService.update(Support.uuid(id, "показатель"), request);
    }

    @GetMapping("/{id}/series")
    public Dtos.MetricDetailResponse series(@PathVariable String id,
                                            @RequestParam(required = false) Instant from,
                                            @RequestParam(required = false) Instant to,
                                            @RequestParam(required = false) Integer step) {
        return analyticsQueryService.metricDetail(Support.uuid(id, "показатель"), from, to, step);
    }

    @GetMapping("/{id}/events")
    public Page<Dtos.EventResponse> events(@PathVariable String id,
                                           @RequestParam(required = false) Instant from,
                                           @RequestParam(required = false) Instant to,
                                           @RequestParam(required = false) Integer page,
                                           @RequestParam(required = false) Integer size) {
        UUID metricId = Support.uuid(id, "показатель");
        return eventQueryService.search(from, to, null, metricId, null, page, size, "eventTime", "desc");
    }

    @PostMapping("/{id}/analyze")
    public Map<String, UUID> analyze(@PathVariable String id) {
        UUID metricId = Support.uuid(id, "показатель");
        UUID jobId = orchestrator.schedule(metricId, "MANUAL", currentUserService.require().getId());
        return Map.of("jobId", jobId);
    }
}
