package kursach.server.web;

import jakarta.validation.Valid;
import kursach.server.dto.Dtos;
import kursach.server.service.AnomalyService;
import kursach.server.service.Support;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/anomalies")
public class AnomalyController {
    private final AnomalyService anomalyService;

    public AnomalyController(AnomalyService anomalyService) {
        this.anomalyService = anomalyService;
    }

    @GetMapping
    public Page<Dtos.AnomalyResponse> list(@RequestParam(required = false) Instant from,
                                           @RequestParam(required = false) Instant to,
                                           @RequestParam(required = false) String processId,
                                           @RequestParam(required = false) String metricId,
                                           @RequestParam(required = false) String severity,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) Integer page,
                                           @RequestParam(required = false) Integer size,
                                           @RequestParam(required = false) String sort,
                                           @RequestParam(required = false) String direction) {
        return anomalyService.search(from, to, Support.uuid(processId, "процесс"), Support.uuid(metricId, "показатель"),
                severity, status, page, size, sort, direction);
    }

    @GetMapping("/{id}")
    public Dtos.AnomalyDetailResponse get(@PathVariable String id) {
        return anomalyService.get(Support.uuid(id, "отклонение"));
    }

    @PatchMapping("/{id}/status")
    public Dtos.AnomalyDetailResponse status(@PathVariable String id, @Valid @RequestBody Dtos.StatusChangeRequest request) {
        return anomalyService.changeStatus(Support.uuid(id, "отклонение"), request);
    }
}
