package kursach.server.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import kursach.server.dto.Dtos;
import kursach.server.service.EventIngestionService;
import kursach.server.service.SourceService;
import kursach.server.service.Support;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/sources")
public class SourceController {
    private final SourceService sourceService;
    private final EventIngestionService ingestionService;

    public SourceController(SourceService sourceService, EventIngestionService ingestionService) {
        this.sourceService = sourceService;
        this.ingestionService = ingestionService;
    }

    @GetMapping
    public List<Dtos.SourceResponse> list() {
        return sourceService.list();
    }

    @GetMapping("/{id}")
    public Dtos.SourceResponse get(@PathVariable String id) {
        return sourceService.get(Support.uuid(id, "источник"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Dtos.SourceResponse create(@Valid @RequestBody Dtos.SourceRequest request) {
        return sourceService.create(request);
    }

    @PutMapping("/{id}/status")
    public Dtos.SourceResponse status(@PathVariable String id, @Valid @RequestBody StatusRequest request) {
        return sourceService.updateStatus(Support.uuid(id, "источник"), request.status());
    }

    @PostMapping("/{id}/test-event")
    public Dtos.IngestResponse testEvent(@PathVariable String id, @Valid @RequestBody TestEventRequest request) {
        var event = sourceService.testEvent(Support.uuid(id, "источник"), request.processCode(), request.metricCode());
        return ingestionService.ingest(event, true);
    }

    public record StatusRequest(@NotBlank String status) {
    }

    public record TestEventRequest(@NotBlank String processCode, @NotBlank String metricCode) {
    }
}
