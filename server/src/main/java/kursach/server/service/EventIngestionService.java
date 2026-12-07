package kursach.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kursach.server.domain.BusinessProcess;
import kursach.server.domain.Codes;
import kursach.server.domain.DataSourceEntity;
import kursach.server.domain.MetricBucket;
import kursach.server.domain.ProcessMetric;
import kursach.server.domain.StreamEvent;
import kursach.server.dto.Dtos;
import kursach.server.repository.BusinessProcessRepository;
import kursach.server.repository.DataSourceRepository;
import kursach.server.repository.MetricBucketRepository;
import kursach.server.repository.ProcessMetricRepository;
import kursach.server.repository.StreamEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class EventIngestionService {
    private final BusinessProcessRepository processes;
    private final ProcessMetricRepository metrics;
    private final DataSourceRepository sources;
    private final StreamEventRepository events;
    private final MetricBucketRepository buckets;
    private final AnalysisOrchestrator orchestrator;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    public EventIngestionService(BusinessProcessRepository processes, ProcessMetricRepository metrics,
                                 DataSourceRepository sources, StreamEventRepository events,
                                 MetricBucketRepository buckets, AnalysisOrchestrator orchestrator,
                                 CurrentUserService currentUserService, ObjectMapper objectMapper) {
        this.processes = processes;
        this.metrics = metrics;
        this.sources = sources;
        this.events = events;
        this.buckets = buckets;
        this.orchestrator = orchestrator;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Dtos.IngestResponse ingest(Dtos.EventIngestRequest request, boolean schedule) {
        Dtos.IngestResponse result = store(request);
        if (schedule && "CREATED".equals(result.status())) {
            orchestrator.schedule(result.metricId(), "EVENT", currentUserId());
        }
        return result;
    }

    @Transactional
    public List<Dtos.IngestResponse> ingestBatch(List<Dtos.EventIngestRequest> requests) {
        if (requests == null || requests.isEmpty() || requests.size() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Пакет должен содержать от 1 до 500 событий");
        }
        List<Dtos.IngestResponse> results = new ArrayList<>();
        Set<UUID> createdMetrics = new HashSet<>();
        for (Dtos.EventIngestRequest request : requests) {
            Dtos.IngestResponse result = store(request);
            results.add(result);
            if ("CREATED".equals(result.status())) {
                createdMetrics.add(result.metricId());
            }
        }
        UUID userId = currentUserId();
        for (UUID metricId : createdMetrics) {
            orchestrator.schedule(metricId, "EVENT", userId);
        }
        return results;
    }

    private Dtos.IngestResponse store(Dtos.EventIngestRequest request) {
        validateTime(request.eventTime());
        BusinessProcess process = processes.findByCode(request.processCode().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неизвестный бизнес-процесс"));
        ProcessMetric metric = metrics.findByProcess_IdAndCode(process.getId(), request.metricCode().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неизвестный показатель процесса"));
        DataSourceEntity source = sources.findByCode(request.sourceCode().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неизвестный источник данных"));
        if (source.getStatus() == Codes.SourceStatus.DISABLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Источник отключён");
        }
        var existing = events.findBySource_IdAndExternalId(source.getId(), request.externalId().trim());
        if (existing.isPresent()) {
            return new Dtos.IngestResponse(existing.get().getId(), request.externalId().trim(), "DUPLICATE", metric.getId());
        }
        StreamEvent event = new StreamEvent();
        event.setExternalId(request.externalId().trim());
        event.setSource(source);
        event.setProcess(process);
        event.setMetric(metric);
        event.setEventTime(request.eventTime());
        event.setEventType(request.eventType().trim());
        event.setNumericValue(request.value());
        event.setUnit(request.unit() == null || request.unit().isBlank() ? metric.getUnit() : request.unit().trim());
        event.setAttributes(attributes(request));
        event.setProcessingStatus(Codes.ProcessingStatus.STORED);
        event.setAnomalous(false);
        try {
            events.saveAndFlush(event);
        } catch (DataIntegrityViolationException exception) {
            var duplicate = events.findBySource_IdAndExternalId(source.getId(), request.externalId().trim());
            if (duplicate.isPresent()) {
                return new Dtos.IngestResponse(duplicate.get().getId(), request.externalId().trim(), "DUPLICATE", metric.getId());
            }
            throw exception;
        }
        upsertBucket(metric, request.eventTime(), request.value());
        if (source.getLastEventAt() == null || request.eventTime().isAfter(source.getLastEventAt())) {
            source.setLastEventAt(request.eventTime());
        }
        return new Dtos.IngestResponse(event.getId(), event.getExternalId(), "CREATED", metric.getId());
    }

    private void upsertBucket(ProcessMetric metric, Instant eventTime, BigDecimal value) {
        Instant start = eventTime.truncatedTo(ChronoUnit.MINUTES);
        MetricBucket bucket = buckets.findByMetric_IdAndBucketStartAndGranularitySeconds(metric.getId(), start, MetricBucket.MINUTE)
                .orElseGet(() -> {
                    MetricBucket created = new MetricBucket();
                    created.setMetric(metric);
                    created.setBucketStart(start);
                    created.setGranularitySeconds(MetricBucket.MINUTE);
                    created.setSampleCount(0);
                    created.setSumValue(BigDecimal.ZERO);
                    created.setMinValue(value);
                    created.setMaxValue(value);
                    created.setAvgValue(BigDecimal.ZERO);
                    return created;
                });
        bucket.addSample(value);
        buckets.save(bucket);
    }

    private String attributes(Dtos.EventIngestRequest request) {
        if (request.attributes() == null || request.attributes().isEmpty()) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(request.attributes());
            return json.length() > 4000 ? json.substring(0, 4000) : json;
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Некорректные дополнительные атрибуты");
        }
    }

    private static void validateTime(Instant eventTime) {
        Instant now = Instant.now();
        if (eventTime.isAfter(now.plus(Duration.ofDays(1)))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Время события слишком далеко в будущем");
        }
        if (eventTime.isBefore(Instant.parse("2000-01-01T00:00:00Z"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Время события слишком далеко в прошлом");
        }
    }

    private UUID currentUserId() {
        return currentUserService.optional().map(user -> user.getId()).orElse(null);
    }
}
