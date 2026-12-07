package kursach.server.service;

import kursach.server.domain.Codes;
import kursach.server.domain.ProcessMetric;
import kursach.server.dto.Dtos;
import kursach.server.repository.AnomalyRepository;
import kursach.server.repository.ProcessMetricRepository;
import kursach.server.repository.StreamEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class MetricService {
    private static final Pattern CODE = Pattern.compile("^[a-z0-9]+(?:_[a-z0-9]+)*$");
    private final ProcessMetricRepository metrics;
    private final ProcessService processes;
    private final StreamEventRepository events;
    private final AnomalyRepository anomalies;
    private final AuditService auditService;

    public MetricService(ProcessMetricRepository metrics, ProcessService processes, StreamEventRepository events,
                         AnomalyRepository anomalies, AuditService auditService) {
        this.metrics = metrics;
        this.processes = processes;
        this.events = events;
        this.anomalies = anomalies;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Dtos.MetricResponse> list(UUID processId) {
        List<ProcessMetric> found = processId == null
                ? metrics.findAllByOrderByNameAsc()
                : metrics.findByProcess_IdOrderByNameAsc(processId);
        return found.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Dtos.MetricResponse get(UUID id) {
        return toResponse(required(id));
    }

    @Transactional
    public Dtos.MetricResponse create(Dtos.MetricRequest request) {
        var process = processes.required(request.processId());
        String code = normalize(request.code());
        if (metrics.findByProcess_IdAndCode(process.getId(), code).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Показатель с таким кодом уже есть у процесса");
        }
        Support.checkRange(request.expectedMin(), request.expectedMax());
        ProcessMetric metric = new ProcessMetric();
        metric.setProcess(process);
        metric.setCode(code);
        metric.setName(request.name().trim());
        metric.setDescription(blank(request.description()));
        metric.setUnit(request.unit().trim());
        metric.setValueKind(enumValue(Codes.ValueKind.class, request.valueKind(), "тип показателя"));
        metric.setAggregation(enumValue(Codes.AggregationType.class, request.aggregation(), "агрегация"));
        metric.setExpectedMin(request.expectedMin());
        metric.setExpectedMax(request.expectedMax());
        metric.setTargetValue(request.targetValue());
        metric.setAlgorithm("AUTO");
        metric.setSensitivity(new java.math.BigDecimal("3.0"));
        metric.setWindowSize(20);
        metric.setMinObservations(12);
        metric.setWarningThreshold(new java.math.BigDecimal("3.0"));
        metric.setCriticalThreshold(new java.math.BigDecimal("5.0"));
        metrics.save(metric);
        auditService.record("METRIC_CREATED", "METRIC", metric.getId().toString(), metric.getCode());
        return toResponse(metric);
    }

    @Transactional
    public Dtos.MetricResponse update(UUID id, Dtos.MetricUpdateRequest request) {
        ProcessMetric metric = required(id);
        if (request.name() != null && !request.name().isBlank()) {
            metric.setName(request.name().trim());
        }
        if (request.description() != null) {
            metric.setDescription(blank(request.description()));
        }
        if (request.unit() != null && !request.unit().isBlank()) {
            metric.setUnit(request.unit().trim());
        }
        Support.checkRange(request.expectedMin(), request.expectedMax());
        metric.setExpectedMin(request.expectedMin());
        metric.setExpectedMax(request.expectedMax());
        metric.setTargetValue(request.targetValue());
        String algorithm = request.algorithm() != null ? request.algorithm() : metric.getAlgorithm();
        var sensitivity = request.sensitivity() != null ? request.sensitivity() : metric.getSensitivity();
        Integer window = request.windowSize() != null ? request.windowSize() : metric.getWindowSize();
        Integer minObs = request.minObservations() != null ? request.minObservations() : metric.getMinObservations();
        var warning = request.warningThreshold() != null ? request.warningThreshold() : metric.getWarningThreshold();
        var critical = request.criticalThreshold() != null ? request.criticalThreshold() : metric.getCriticalThreshold();
        Support.checkAnalysis(algorithm, sensitivity, window, minObs, warning, critical);
        metric.setAlgorithm(algorithm);
        metric.setSensitivity(sensitivity);
        metric.setWindowSize(window);
        metric.setMinObservations(minObs);
        metric.setWarningThreshold(warning);
        metric.setCriticalThreshold(critical);
        auditService.record("METRIC_UPDATED", "METRIC", metric.getId().toString(), metric.getCode());
        return toResponse(metric);
    }

    public ProcessMetric required(UUID id) {
        return metrics.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Показатель не найден"));
    }

    public Dtos.MetricResponse toResponse(ProcessMetric metric) {
        return new Dtos.MetricResponse(
                metric.getId(),
                metric.getProcess().getId(),
                metric.getProcess().getCode(),
                metric.getProcess().getName(),
                metric.getCode(),
                metric.getName(),
                metric.getDescription(),
                metric.getUnit(),
                metric.getValueKind().name(),
                metric.getAggregation().name(),
                metric.getExpectedMin(),
                metric.getExpectedMax(),
                metric.getTargetValue(),
                metric.getAlgorithm(),
                metric.getSensitivity(),
                metric.getWindowSize(),
                metric.getMinObservations(),
                metric.getWarningThreshold(),
                metric.getCriticalThreshold(),
                events.countByMetric_Id(metric.getId()),
                anomalies.countByMetric_Id(metric.getId())
        );
    }

    private static String normalize(String code) {
        String normalized = code == null ? "" : code.trim().toLowerCase();
        if (!CODE.matcher(normalized).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Код показателя: строчные латинские буквы, цифры и подчёркивание");
        }
        return normalized;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw, String title) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase());
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Недопустимое значение: " + title);
        }
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

}
