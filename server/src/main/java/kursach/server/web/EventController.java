package kursach.server.web;

import jakarta.validation.Valid;
import kursach.server.dto.Dtos;
import kursach.server.service.EventIngestionService;
import kursach.server.service.EventQueryService;
import kursach.server.service.Support;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/events")
public class EventController {
    private final EventIngestionService ingestionService;
    private final EventQueryService eventQueryService;

    public EventController(EventIngestionService ingestionService, EventQueryService eventQueryService) {
        this.ingestionService = ingestionService;
        this.eventQueryService = eventQueryService;
    }

    @PostMapping
    public ResponseEntity<Dtos.IngestResponse> ingest(@Valid @RequestBody Dtos.EventIngestRequest request) {
        Dtos.IngestResponse response = ingestionService.ingest(request, true);
        if ("CREATED".equals(response.status())) {
            return ResponseEntity.status(201).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/batch")
    public List<Dtos.IngestResponse> batch(@Valid @RequestBody Dtos.EventBatchRequest request) {
        return ingestionService.ingestBatch(request.events());
    }

    @GetMapping
    public Page<Dtos.EventResponse> list(@RequestParam(required = false) Instant from,
                                         @RequestParam(required = false) Instant to,
                                         @RequestParam(required = false) String processId,
                                         @RequestParam(required = false) String metricId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size,
                                         @RequestParam(required = false) String sort,
                                         @RequestParam(required = false) String direction) {
        return eventQueryService.search(from, to, Support.uuid(processId, "процесс"), Support.uuid(metricId, "показатель"),
                status, page, size, sort, direction);
    }
}
