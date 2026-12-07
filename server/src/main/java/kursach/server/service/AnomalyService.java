package kursach.server.service;

import kursach.server.domain.Anomaly;
import kursach.server.domain.AnomalyStatusHistory;
import kursach.server.domain.Codes;
import kursach.server.domain.Recommendation;
import kursach.server.dto.Dtos;
import kursach.server.repository.AnomalyRepository;
import kursach.server.repository.AnomalyStatusHistoryRepository;
import kursach.server.repository.RecommendationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AnomalyService {
    private static final Set<String> SORTS = Set.of("detectedAt", "deviationScore", "severity");
    private final AnomalyRepository anomalies;
    private final RecommendationRepository recommendations;
    private final AnomalyStatusHistoryRepository history;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public AnomalyService(AnomalyRepository anomalies, RecommendationRepository recommendations,
                          AnomalyStatusHistoryRepository history, CurrentUserService currentUserService,
                          AuditService auditService) {
        this.anomalies = anomalies;
        this.recommendations = recommendations;
        this.history = history;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<Dtos.AnomalyResponse> search(Instant from, Instant to, UUID processId, UUID metricId,
                                             String severity, String status, Integer page, Integer size,
                                             String sort, String direction) {
        Support.TimeWindow window = Support.TimeWindow.resolve(from, to);
        Codes.Severity severityValue = parse(Codes.Severity.class, severity, "степень серьёзности");
        Codes.AnomalyStatus statusValue = parse(Codes.AnomalyStatus.class, status, "статус отклонения");
        Specification<Anomaly> specification = (root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (processId != null) {
                predicates.add(cb.equal(root.get("metric").get("process").get("id"), processId));
            }
            if (metricId != null) {
                predicates.add(cb.equal(root.get("metric").get("id"), metricId));
            }
            if (severityValue != null) {
                predicates.add(cb.equal(root.get("severity"), severityValue));
            }
            if (statusValue != null) {
                predicates.add(cb.equal(root.get("status"), statusValue));
            }
            predicates.add(cb.greaterThanOrEqualTo(root.get("detectedAt"), window.from()));
            predicates.add(cb.lessThan(root.get("detectedAt"), window.to()));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return anomalies.findAll(specification, Support.page(page, size, sort, direction, SORTS, "detectedAt"))
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Dtos.AnomalyDetailResponse get(UUID id) {
        Anomaly anomaly = required(id);
        List<Dtos.StatusHistoryResponse> rows = history.findByAnomaly_IdOrderByChangedAtAsc(id).stream()
                .map(row -> new Dtos.StatusHistoryResponse(
                        row.getOldStatus() == null ? null : row.getOldStatus().name(),
                        row.getNewStatus().name(),
                        row.getNote(),
                        row.getChangedAt()
                ))
                .toList();
        return new Dtos.AnomalyDetailResponse(toResponse(anomaly), rows);
    }

    @Transactional
    public Dtos.AnomalyDetailResponse changeStatus(UUID id, Dtos.StatusChangeRequest request) {
        Anomaly anomaly = required(id);
        Codes.AnomalyStatus next;
        try {
            next = Codes.AnomalyStatus.valueOf(request.status().trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Статус: NEW, IN_REVIEW или RESOLVED");
        }
        Codes.AnomalyStatus previous = anomaly.getStatus();
        if (previous != next) {
            anomaly.setStatus(next);
            AnomalyStatusHistory row = new AnomalyStatusHistory();
            row.setAnomaly(anomaly);
            row.setOldStatus(previous);
            row.setNewStatus(next);
            row.setNote(request.note());
            row.setChangedBy(currentUserService.require().getId());
            history.save(row);
            auditService.record("ANOMALY_STATUS", "ANOMALY", id.toString(), previous + " -> " + next);
        }
        return get(id);
    }

    public Dtos.AnomalyResponse toResponse(Anomaly anomaly) {
        String recommendation = recommendations.findByAnomaly_IdOrderByCreatedAtAsc(anomaly.getId()).stream()
                .map(Recommendation::getBody)
                .collect(Collectors.joining(" "));
        return new Dtos.AnomalyResponse(
                anomaly.getId(),
                anomaly.getDetectedAt(),
                anomaly.getMetric().getProcess().getId(),
                anomaly.getMetric().getProcess().getName(),
                anomaly.getMetric().getId(),
                anomaly.getMetric().getName(),
                anomaly.getMetric().getUnit(),
                anomaly.getActualValue(),
                anomaly.getExpectedValue(),
                anomaly.getDeviationScore(),
                anomaly.getSeverity().name(),
                anomaly.getAlgorithm(),
                anomaly.getAlgorithmVersion(),
                anomaly.getStatus().name(),
                anomaly.getExplanation(),
                recommendation.isBlank() ? null : recommendation
        );
    }

    private Anomaly required(UUID id) {
        return anomalies.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Отклонение не найдено"));
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, String title) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Недопустимое значение: " + title);
        }
    }
}
