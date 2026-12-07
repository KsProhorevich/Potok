package kursach.server.repository;

import kursach.server.domain.Codes;
import kursach.server.domain.StreamEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StreamEventRepository extends JpaRepository<StreamEvent, UUID>, JpaSpecificationExecutor<StreamEvent> {
    Optional<StreamEvent> findBySource_IdAndExternalId(UUID sourceId, String externalId);

    boolean existsByMetric_IdAndProcessingStatus(UUID metricId, Codes.ProcessingStatus processingStatus);

    long countByEventTimeGreaterThanEqualAndEventTimeLessThan(Instant from, Instant to);

    long countByAnomalousIsTrueAndEventTimeGreaterThanEqualAndEventTimeLessThan(Instant from, Instant to);

    long countByProcess_Id(UUID processId);

    long countByMetric_Id(UUID metricId);

    long countBySource_Id(UUID sourceId);

    Optional<StreamEvent> findFirstByOrderByEventTimeDesc();

    Optional<StreamEvent> findFirstBySource_IdOrderByEventTimeDesc(UUID sourceId);

    Optional<StreamEvent> findFirstByMetric_IdAndEventTimeGreaterThanEqualAndEventTimeLessThanOrderByEventTimeAsc(
            UUID metricId, Instant from, Instant to);

    @Query("""
            select avg(e.numericValue) from StreamEvent e
            where e.metric.code = :code and e.eventTime >= :from and e.eventTime < :to
            """)
    Double averageByMetricCode(@Param("code") String code, @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select coalesce(sum(e.numericValue), 0) from StreamEvent e
            where e.metric.code = :code and e.eventTime >= :from and e.eventTime < :to
            """)
    BigDecimal sumByMetricCode(@Param("code") String code, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select distinct e.metric.id from StreamEvent e where e.processingStatus in :statuses")
    List<UUID> findMetricIdsByStatuses(@Param("statuses") Collection<Codes.ProcessingStatus> statuses);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update StreamEvent e set e.processingStatus = :status
            where e.metric.id = :metricId and e.processingStatus in :from
            """)
    int updateStatus(
            @Param("metricId") UUID metricId,
            @Param("from") Collection<Codes.ProcessingStatus> from,
            @Param("status") Codes.ProcessingStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update StreamEvent e set e.anomalous = false
            where e.metric.id = :metricId and e.eventTime >= :from and e.eventTime < :to
            """)
    int clearAnomalous(@Param("metricId") UUID metricId, @Param("from") Instant from, @Param("to") Instant to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update StreamEvent e set e.anomalous = true
            where e.metric.id = :metricId and e.eventTime >= :from and e.eventTime < :to
            """)
    int markAnomalous(@Param("metricId") UUID metricId, @Param("from") Instant from, @Param("to") Instant to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StreamEvent e where e.eventTime < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
