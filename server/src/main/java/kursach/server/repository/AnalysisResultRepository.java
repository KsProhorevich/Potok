package kursach.server.repository;

import kursach.server.domain.AnalysisResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisResultRepository extends JpaRepository<AnalysisResult, UUID> {
    Optional<AnalysisResult> findByMetric_IdAndPointTimeAndAlgorithm(UUID metricId, Instant pointTime, String algorithm);
}
