package kursach.server.repository;

import kursach.server.domain.Anomaly;
import kursach.server.domain.Codes;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnomalyRepository extends JpaRepository<Anomaly, UUID>, JpaSpecificationExecutor<Anomaly> {
    Optional<Anomaly> findByAnalysisResult_Id(UUID analysisResultId);

    long countByDetectedAtGreaterThanEqualAndDetectedAtLessThan(Instant from, Instant to);

    long countBySeverityAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(
            Codes.Severity severity, Instant from, Instant to);

    long countByMetric_Process_Id(UUID processId);

    long countByMetric_Id(UUID metricId);

    long countByMetric_IdAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(UUID metricId, Instant from, Instant to);

    List<Anomaly> findByMetric_IdAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(
            UUID metricId, Instant from, Instant to);

    List<Anomaly> findTop8ByDetectedAtGreaterThanEqualAndDetectedAtLessThanOrderByDetectedAtDesc(
            Instant from, Instant to);

    List<Anomaly> findByDetectedAtGreaterThanEqualAndDetectedAtLessThan(Instant from, Instant to);
}
