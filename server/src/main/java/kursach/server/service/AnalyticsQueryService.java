package kursach.server.service;

import kursach.server.domain.Anomaly;
import kursach.server.domain.Codes;
import kursach.server.domain.MetricBucket;
import kursach.server.domain.ProcessMetric;
import kursach.server.dto.Dtos;
import kursach.server.repository.AnalysisJobRepository;
import kursach.server.repository.AnomalyRepository;
import kursach.server.repository.MetricBucketRepository;
import kursach.server.repository.ProcessMetricRepository;
import kursach.server.repository.StreamEventRepository;
import kursach.server.ai.AiGateway;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class AnalyticsQueryService {
    private final StreamEventRepository events;
    private final AnomalyRepository anomalies;
    private final ProcessMetricRepository metrics;
    private final MetricBucketRepository buckets;
    private final AnalysisJobRepository jobs;
    private final MetricService metricService;
    private final AnomalyService anomalyService;
    private final SettingsService settingsService;
    private final AiGateway aiGateway;

    public AnalyticsQueryService(StreamEventRepository events, AnomalyRepository anomalies, ProcessMetricRepository metrics,
                                 MetricBucketRepository buckets, AnalysisJobRepository jobs, MetricService metricService,
                                 AnomalyService anomalyService, SettingsService settingsService, AiGateway aiGateway) {
        this.events = events;
        this.anomalies = anomalies;
        this.metrics = metrics;
        this.buckets = buckets;
        this.jobs = jobs;
        this.metricService = metricService;
        this.anomalyService = anomalyService;
        this.settingsService = settingsService;
        this.aiGateway = aiGateway;
    }

    @Transactional(readOnly = true)
    public Dtos.DashboardResponse dashboard(Instant from, Instant to, UUID processId) {
        Support.TimeWindow window = Support.TimeWindow.resolve(from, to);
        long eventCount = events.countByEventTimeGreaterThanEqualAndEventTimeLessThan(window.from(), window.to());
        long anomalyCount = anomalies.countByDetectedAtGreaterThanEqualAndDetectedAtLessThan(window.from(), window.to());
        long criticalCount = anomalies.countBySeverityAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(
                Codes.Severity.CRITICAL, window.from(), window.to());
        long anomalousEvents = events.countByAnomalousIsTrueAndEventTimeGreaterThanEqualAndEventTimeLessThan(window.from(), window.to());
        double share = eventCount == 0 ? 0 : (double) anomalousEvents / eventCount;
        Double average = events.averageByMetricCode("order_processing_time", window.from(), window.to());
        BigDecimal errors = events.sumByMetricCode("error_count", window.from(), window.to());
        Instant last = events.findFirstByOrderByEventTimeDesc().map(event -> event.getEventTime()).orElse(null);
        List<Dtos.MetricSeries> series = seriesFor(processId, window, 300);
        List<Dtos.AnomalyResponse> recent = anomalies
                .findTop8ByDetectedAtGreaterThanEqualAndDetectedAtLessThanOrderByDetectedAtDesc(window.from(), window.to())
                .stream().map(anomalyService::toResponse).toList();
        List<Anomaly> period = anomalies.findByDetectedAtGreaterThanEqualAndDetectedAtLessThan(window.from(), window.to());
        long warnings = period.stream().filter(item -> item.getSeverity() == Codes.Severity.WARNING).count();
        long criticals = period.stream().filter(item -> item.getSeverity() == Codes.Severity.CRITICAL).count();
        TreeMap<Instant, Long> timeline = new TreeMap<>();
        for (Anomaly anomaly : period) {
            timeline.merge(anomaly.getDetectedAt().truncatedTo(ChronoUnit.HOURS), 1L, Long::sum);
        }
        List<Dtos.SeriesPoint> timelinePoints = timeline.entrySet().stream()
                .map(entry -> new Dtos.SeriesPoint(entry.getKey(), BigDecimal.valueOf(entry.getValue()), entry.getValue()))
                .toList();
        return new Dtos.DashboardResponse(
                eventCount,
                anomalyCount,
                criticalCount,
                roundShare(share),
                average == null ? null : BigDecimal.valueOf(average).setScale(2, RoundingMode.HALF_UP),
                errors,
                aiGateway.status(),
                last,
                settingsService.isTrue("generator.enabled"),
                series,
                recent,
                List.of(new Dtos.NamedCount("Предупреждение", warnings), new Dtos.NamedCount("Критическая", criticals)),
                timelinePoints
        );
    }

    @Transactional(readOnly = true)
    public Dtos.MetricDetailResponse metricDetail(UUID metricId, Instant from, Instant to, Integer stepSeconds) {
        ProcessMetric metric = metricService.required(metricId);
        Support.TimeWindow window = Support.TimeWindow.resolve(from, to);
        int step = Support.step(stepSeconds);
        List<MetricBucket> raw = buckets.findByMetric_IdAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
                metricId, window.from(), window.to());
        List<SeriesAggregator.Point> aggregated = SeriesAggregator.aggregate(raw, step);
        List<Dtos.SeriesPoint> points = aggregated.stream()
                .map(point -> new Dtos.SeriesPoint(point.timestamp(), point.value(), point.samples()))
                .toList();
        List<Dtos.AnomalyMarker> markers = anomalies
                .findByMetric_IdAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(metricId, window.from(), window.to())
                .stream()
                .map(item -> new Dtos.AnomalyMarker(item.getId(), item.getDetectedAt(), item.getActualValue(),
                        item.getSeverity().name(), item.getAlgorithm()))
                .toList();
        BigDecimal min = null;
        BigDecimal max = null;
        BigDecimal sum = BigDecimal.ZERO;
        for (Dtos.SeriesPoint point : points) {
            min = min == null || point.value().compareTo(min) < 0 ? point.value() : min;
            max = max == null || point.value().compareTo(max) > 0 ? point.value() : max;
            sum = sum.add(point.value());
        }
        BigDecimal average = points.isEmpty() ? null : sum.divide(BigDecimal.valueOf(points.size()), 6, RoundingMode.HALF_UP);
        return new Dtos.MetricDetailResponse(
                metricService.toResponse(metric),
                points,
                markers,
                average,
                min,
                max,
                events.countByMetric_Id(metricId),
                anomalies.countByMetric_IdAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(metricId, window.from(), window.to())
        );
    }

    @Transactional(readOnly = true)
    public List<Dtos.MetricSeries> compare(List<UUID> metricIds, Instant from, Instant to, Integer stepSeconds) {
        if (metricIds == null || metricIds.isEmpty() || metricIds.size() > 4) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Выберите от 1 до 4 показателей");
        }
        Support.TimeWindow window = Support.TimeWindow.resolve(from, to);
        int step = Support.step(stepSeconds);
        List<Dtos.MetricSeries> series = new ArrayList<>();
        for (UUID metricId : metricIds) {
            ProcessMetric metric = metricService.required(metricId);
            series.add(toSeries(metric, window, step));
        }
        return series;
    }

    @Transactional(readOnly = true)
    public Dtos.JobResponse job(UUID id) {
        var found = jobs.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Задание анализа не найдено"));
        return new Dtos.JobResponse(
                found.getId(),
                found.getMetric().getId(),
                found.getStatus().name(),
                found.getTriggerType(),
                found.getResultSummary(),
                found.getErrorMessage(),
                found.getCreatedAt(),
                found.getFinishedAt()
        );
    }

    private List<Dtos.MetricSeries> seriesFor(UUID processId, Support.TimeWindow window, int step) {
        List<ProcessMetric> selected;
        if (processId != null) {
            selected = metrics.findByProcess_IdOrderByNameAsc(processId);
        } else {
            selected = metrics.findAllByOrderByNameAsc().stream()
                    .filter(metric -> metric.getProcess().getCode().equals("order-processing"))
                    .toList();
        }
        return selected.stream()
                .sorted(Comparator.comparing(ProcessMetric::getCode))
                .limit(3)
                .map(metric -> toSeries(metric, window, step))
                .toList();
    }

    private Dtos.MetricSeries toSeries(ProcessMetric metric, Support.TimeWindow window, int step) {
        List<MetricBucket> raw = buckets.findByMetric_IdAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
                metric.getId(), window.from(), window.to());
        List<Dtos.SeriesPoint> points = SeriesAggregator.aggregate(raw, step).stream()
                .map(point -> new Dtos.SeriesPoint(point.timestamp(), point.value(), point.samples()))
                .toList();
        return new Dtos.MetricSeries(metric.getId(), metric.getCode(), metric.getName(), metric.getUnit(), points);
    }

    private static double roundShare(double share) {
        return BigDecimal.valueOf(share).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }
}
