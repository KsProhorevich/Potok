package kursach.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kursach.server.ai.AiExceptions;
import kursach.server.ai.AiGateway;
import kursach.server.ai.AiModels;
import kursach.server.domain.AnalysisJob;
import kursach.server.domain.AnalysisResult;
import kursach.server.domain.Anomaly;
import kursach.server.domain.AnomalyStatusHistory;
import kursach.server.domain.Codes;
import kursach.server.domain.MetricBucket;
import kursach.server.domain.ProcessMetric;
import kursach.server.domain.Recommendation;
import kursach.server.repository.AnalysisJobRepository;
import kursach.server.repository.AnalysisResultRepository;
import kursach.server.repository.AnomalyRepository;
import kursach.server.repository.AnomalyStatusHistoryRepository;
import kursach.server.repository.MetricBucketRepository;
import kursach.server.repository.RecommendationRepository;
import kursach.server.repository.StreamEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AnalysisWorker {
    private static final Logger log = LoggerFactory.getLogger(AnalysisWorker.class);
    private final AnalysisJobRepository jobs;
    private final MetricBucketRepository buckets;
    private final AnalysisResultRepository results;
    private final AnomalyRepository anomalies;
    private final RecommendationRepository recommendations;
    private final AnomalyStatusHistoryRepository history;
    private final StreamEventRepository events;
    private final AiGateway gateway;
    private final ObjectMapper objectMapper;
    private final AnalysisOrchestrator orchestrator;
    private final AnalysisWorker self;

    public AnalysisWorker(AnalysisJobRepository jobs, MetricBucketRepository buckets, AnalysisResultRepository results,
                          AnomalyRepository anomalies, RecommendationRepository recommendations,
                          AnomalyStatusHistoryRepository history, StreamEventRepository events,
                          AiGateway gateway, ObjectMapper objectMapper,
                          @org.springframework.context.annotation.Lazy AnalysisOrchestrator orchestrator,
                          @org.springframework.context.annotation.Lazy AnalysisWorker self) {
        this.jobs = jobs;
        this.buckets = buckets;
        this.results = results;
        this.anomalies = anomalies;
        this.recommendations = recommendations;
        this.history = history;
        this.events = events;
        this.gateway = gateway;
        this.objectMapper = objectMapper;
        this.orchestrator = orchestrator;
        this.self = self;
    }

    @Async("analysisExecutor")
    public void runAsync(UUID jobId) {
        self.execute(jobId);
    }

    @Transactional
    public void followUp(UUID metricId) {
        if (events.existsByMetric_IdAndProcessingStatus(metricId, Codes.ProcessingStatus.STORED)) {
            orchestrator.schedule(metricId, "FOLLOW_UP", null);
        }
    }

    @Transactional
    public void execute(UUID jobId) {
        AnalysisJob job = jobs.findById(jobId).orElse(null);
        if (job == null) {
            return;
        }
        UUID metricId = job.getMetric().getId();
        job.setStatus(Codes.JobStatus.RUNNING);
        try {
            ProcessMetric metric = job.getMetric();
            List<MetricBucket> series = new ArrayList<>(buckets.findTop500ByMetric_IdOrderByBucketStartDesc(metricId));
            Collections.reverse(series);
            if (series.isEmpty()) {
                complete(jobId, metricId, Codes.JobStatus.COMPLETED, "Нет интервалов для анализа", null,
                        List.of(Codes.ProcessingStatus.STORED, Codes.ProcessingStatus.ANALYSIS_UNAVAILABLE),
                        Codes.ProcessingStatus.ANALYZED);
                return;
            }
            AiModels.Response response = gateway.analyze(request(metric, series));
            apply(job, metric, series, response);
            complete(jobId, metricId, Codes.JobStatus.COMPLETED, response.summary(), null,
                    List.of(Codes.ProcessingStatus.STORED, Codes.ProcessingStatus.ANALYSIS_UNAVAILABLE),
                    Codes.ProcessingStatus.ANALYZED);
        } catch (AiExceptions.AiUnavailableException exception) {
            complete(jobId, metricId, Codes.JobStatus.UNAVAILABLE, null, exception.getMessage(),
                    List.of(Codes.ProcessingStatus.STORED), Codes.ProcessingStatus.ANALYSIS_UNAVAILABLE);
        } catch (AiExceptions.AiRejectedException exception) {
            finish(jobId, Codes.JobStatus.FAILED, null, exception.getMessage());
        } catch (RuntimeException exception) {
            log.error("Сбой анализа показателя {}", metricId, exception);
            finish(jobId, Codes.JobStatus.FAILED, null, "Не удалось завершить анализ");
        }
    }

    private void complete(UUID jobId, UUID metricId, Codes.JobStatus status, String summary, String error,
                          List<Codes.ProcessingStatus> from, Codes.ProcessingStatus eventStatus) {
        events.updateStatus(metricId, from, eventStatus);
        finish(jobId, status, summary, error);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    self.followUp(metricId);
                }
            });
        } else {
            self.followUp(metricId);
        }
    }

    private void apply(AnalysisJob job, ProcessMetric metric, List<MetricBucket> series, AiModels.Response response) {
        Instant from = series.get(0).getBucketStart();
        Instant to = series.get(series.size() - 1).getBucketStart().plusSeconds(MetricBucket.MINUTE);
        events.clearAnomalous(metric.getId(), from, to);
        String parameters = parameters(response);
        Set<Instant> confirmed = new HashSet<>();
        if (response.observations() != null) {
            for (AiModels.Observation observation : response.observations()) {
                if (observation == null || !observation.anomaly() || observation.id() == null) {
                    continue;
                }
                UUID bucketId;
                try {
                    bucketId = UUID.fromString(observation.id());
                } catch (IllegalArgumentException exception) {
                    continue;
                }
                MetricBucket bucket = buckets.findById(bucketId).orElse(null);
                if (bucket == null) {
                    continue;
                }
                confirmed.add(bucket.getBucketStart());
                String algorithm = Support.limit(observation.algorithm() == null ? response.algorithm() : observation.algorithm(), 160);
                AnalysisResult result = results.findByMetric_IdAndPointTimeAndAlgorithm(metric.getId(), bucket.getBucketStart(), algorithm)
                        .orElseGet(AnalysisResult::new);
                result.setJob(job);
                result.setMetric(metric);
                result.setBucket(bucket);
                result.setPointTime(bucket.getBucketStart());
                result.setAlgorithm(algorithm);
                result.setAlgorithmVersion(observation.algorithmVersion() == null ? "1.0.0" : observation.algorithmVersion());
                result.setParameters(parameters);
                result.setActualValue(observation.actualValue() == null ? bucket.representative() : observation.actualValue());
                result.setExpectedValue(observation.expectedValue());
                result.setDeviationScore(boundedScore(observation.deviationScore()));
                result.setSeverity(severity(observation.severity(), result.getDeviationScore(), metric.getCriticalThreshold()));
                result.setAnomaly(true);
                result.setExplanation(Support.limit(observation.explanation(), 4000));
                result.setAnalyzedAt(Instant.now());
                var sample = events.findFirstByMetric_IdAndEventTimeGreaterThanEqualAndEventTimeLessThanOrderByEventTimeAsc(
                        metric.getId(), bucket.getBucketStart(), bucket.getBucketStart().plusSeconds(MetricBucket.MINUTE));
                sample.ifPresent(result::setEvent);
                results.saveAndFlush(result);

                Anomaly anomaly = anomalies.findByAnalysisResult_Id(result.getId()).orElse(null);
                if (anomaly != null && anomaly.getStatus() == Codes.AnomalyStatus.RESOLVED) {
                    events.markAnomalous(metric.getId(), bucket.getBucketStart(), bucket.getBucketStart().plusSeconds(MetricBucket.MINUTE));
                    continue;
                }
                boolean created = anomaly == null;
                if (created) {
                    anomaly = new Anomaly();
                    anomaly.setAnalysisResult(result);
                    anomaly.setStatus(Codes.AnomalyStatus.NEW);
                    anomaly.setMetric(metric);
                }
                anomaly.setBucket(bucket);
                sample.ifPresent(anomaly::setEvent);
                anomaly.setDetectedAt(bucket.getBucketStart());
                anomaly.setActualValue(result.getActualValue());
                anomaly.setExpectedValue(result.getExpectedValue());
                anomaly.setDeviationScore(result.getDeviationScore());
                anomaly.setSeverity(result.getSeverity());
                anomaly.setAlgorithm(result.getAlgorithm());
                anomaly.setAlgorithmVersion(result.getAlgorithmVersion());
                anomaly.setExplanation(result.getExplanation());
                anomalies.saveAndFlush(anomaly);
                if (created) {
                    AnomalyStatusHistory row = new AnomalyStatusHistory();
                    row.setAnomaly(anomaly);
                    row.setOldStatus(null);
                    row.setNewStatus(Codes.AnomalyStatus.NEW);
                    row.setNote("Отклонение обнаружено автоматически");
                    history.save(row);
                }
                if (created || anomaly.getStatus() == Codes.AnomalyStatus.NEW) {
                    recommendations.deleteByAnomaly_Id(anomaly.getId());
                    if (observation.recommendation() != null && !observation.recommendation().isBlank()) {
                        Recommendation recommendation = new Recommendation();
                        recommendation.setAnomaly(anomaly);
                        recommendation.setBody(Support.limit(observation.recommendation(), 4000));
                        recommendations.save(recommendation);
                    }
                }
                events.markAnomalous(metric.getId(), bucket.getBucketStart(), bucket.getBucketStart().plusSeconds(MetricBucket.MINUTE));
            }
        }
        for (Anomaly existing : anomalies.findByMetric_IdAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(metric.getId(), from, to)) {
            if (existing.getStatus() == Codes.AnomalyStatus.NEW && !confirmed.contains(existing.getDetectedAt())) {
                existing.setStatus(Codes.AnomalyStatus.RESOLVED);
                AnomalyStatusHistory row = new AnomalyStatusHistory();
                row.setAnomaly(existing);
                row.setOldStatus(Codes.AnomalyStatus.NEW);
                row.setNewStatus(Codes.AnomalyStatus.RESOLVED);
                row.setNote("Повторный анализ не подтвердил отклонение");
                history.save(row);
            }
        }
    }

    private AiModels.Request request(ProcessMetric metric, List<MetricBucket> series) {
        List<AiModels.Point> points = series.stream()
                .map(bucket -> new AiModels.Point(bucket.getId().toString(), bucket.getBucketStart(), bucket.representative()))
                .toList();
        return new AiModels.Request(
                metric.getCode(),
                metric.getAlgorithm(),
                metric.getSensitivity(),
                metric.getWindowSize(),
                metric.getMinObservations(),
                metric.getWarningThreshold(),
                metric.getCriticalThreshold(),
                metric.getExpectedMin(),
                metric.getExpectedMax(),
                metric.getTargetValue(),
                points
        );
    }

    private String parameters(AiModels.Response response) {
        try {
            return objectMapper.writeValueAsString(response.parameters() == null ? java.util.Map.of() : response.parameters());
        } catch (JsonProcessingException exception) {
            return "{}";
        }
    }

    private static BigDecimal boundedScore(BigDecimal value) {
        BigDecimal max = new BigDecimal("99999999.9999");
        BigDecimal capped = value == null ? BigDecimal.ZERO : value;
        if (capped.compareTo(max) > 0) {
            capped = max;
        }
        if (capped.compareTo(BigDecimal.ZERO) < 0) {
            capped = BigDecimal.ZERO;
        }
        return capped.setScale(4, RoundingMode.HALF_UP);
    }

    private static Codes.Severity severity(String raw, BigDecimal score, BigDecimal critical) {
        if ("CRITICAL".equalsIgnoreCase(raw)) {
            return Codes.Severity.CRITICAL;
        }
        if (score != null && critical != null && score.compareTo(critical) >= 0) {
            return Codes.Severity.CRITICAL;
        }
        return Codes.Severity.WARNING;
    }

    private void finish(UUID jobId, Codes.JobStatus status, String summary, String error) {
        AnalysisJob job = jobs.findById(jobId).orElse(null);
        if (job == null) {
            return;
        }
        job.setStatus(status);
        job.setResultSummary(Support.limit(summary, 4000));
        job.setErrorMessage(Support.limit(error, 2000));
        job.setFinishedAt(Instant.now());
    }
}
