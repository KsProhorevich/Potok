package kursach.server.repository;

import kursach.server.domain.MetricBucket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MetricBucketRepository extends JpaRepository<MetricBucket, UUID> {
    Optional<MetricBucket> findByMetric_IdAndBucketStartAndGranularitySeconds(
            UUID metricId, Instant bucketStart, Integer granularitySeconds);

    List<MetricBucket> findByMetric_IdAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
            UUID metricId, Instant from, Instant to);

    List<MetricBucket> findTop500ByMetric_IdOrderByBucketStartDesc(UUID metricId);
}
