package kursach.server.repository;

import kursach.server.domain.AnalysisJob;
import kursach.server.domain.Codes;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisJobRepository extends JpaRepository<AnalysisJob, UUID> {
    boolean existsByMetric_IdAndStatusInAndCreatedAtAfter(
            UUID metricId, Collection<Codes.JobStatus> statuses, Instant after);

    Optional<AnalysisJob> findFirstByMetric_IdOrderByCreatedAtDesc(UUID metricId);
}
