package kursach.server.repository;

import kursach.server.domain.ProcessMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProcessMetricRepository extends JpaRepository<ProcessMetric, UUID> {
    List<ProcessMetric> findByProcess_IdOrderByNameAsc(UUID processId);

    Optional<ProcessMetric> findByProcess_IdAndCode(UUID processId, String code);

    Optional<ProcessMetric> findByProcess_CodeAndCode(String processCode, String metricCode);

    List<ProcessMetric> findAllByOrderByNameAsc();

    @Query("select metric from ProcessMetric metric join fetch metric.process")
    List<ProcessMetric> findAllWithProcess();
}
