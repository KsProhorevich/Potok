package kursach.server.service;

import kursach.server.domain.Codes;
import kursach.server.domain.StreamEvent;
import kursach.server.dto.Dtos;
import kursach.server.repository.StreamEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
public class EventQueryService {
    private static final Set<String> SORTS = Set.of("eventTime", "numericValue");
    private final StreamEventRepository events;

    public EventQueryService(StreamEventRepository events) {
        this.events = events;
    }

    @Transactional(readOnly = true)
    public Page<Dtos.EventResponse> search(Instant from, Instant to, UUID processId, UUID metricId,
                                           String status, Integer page, Integer size, String sort, String direction) {
        Support.TimeWindow window = Support.TimeWindow.resolve(from, to);
        Codes.ProcessingStatus processingStatus = parseStatus(status);
        Specification<StreamEvent> specification = (root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (processId != null) {
                predicates.add(cb.equal(root.get("process").get("id"), processId));
            }
            if (metricId != null) {
                predicates.add(cb.equal(root.get("metric").get("id"), metricId));
            }
            if (processingStatus != null) {
                predicates.add(cb.equal(root.get("processingStatus"), processingStatus));
            }
            predicates.add(cb.greaterThanOrEqualTo(root.get("eventTime"), window.from()));
            predicates.add(cb.lessThan(root.get("eventTime"), window.to()));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return events.findAll(specification, Support.page(page, size, sort, direction, SORTS, "eventTime"))
                .map(this::toResponse);
    }

    private Dtos.EventResponse toResponse(StreamEvent event) {
        return new Dtos.EventResponse(
                event.getId(),
                event.getExternalId(),
                event.getEventTime(),
                event.getProcess().getId(),
                event.getProcess().getName(),
                event.getMetric().getId(),
                event.getMetric().getName(),
                event.getUnit(),
                event.getNumericValue(),
                event.getSource().getId(),
                event.getSource().getName(),
                event.getEventType(),
                event.getProcessingStatus().name(),
                event.isAnomalous()
        );
    }

    private static Codes.ProcessingStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return Codes.ProcessingStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неизвестный статус обработки");
        }
    }
}
