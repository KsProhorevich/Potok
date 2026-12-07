package kursach.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "analysis_results",
        uniqueConstraints = @UniqueConstraint(columnNames = {"metric_id", "point_time", "algorithm"})
)
@Getter
@Setter
@NoArgsConstructor
public class AnalysisResult {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id")
    private AnalysisJob job;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "metric_id", nullable = false)
    private ProcessMetric metric;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bucket_id")
    private MetricBucket bucket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private StreamEvent event;

    @Column(nullable = false)
    private Instant pointTime;

    @Column(nullable = false, length = 160)
    private String algorithm;

    @Column(nullable = false, length = 32)
    private String algorithmVersion;

    @Column(columnDefinition = "text")
    private String parameters;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal actualValue;

    @Column(precision = 18, scale = 6)
    private BigDecimal expectedValue;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal deviationScore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Codes.Severity severity;

    @Column(nullable = false)
    private boolean anomaly;

    @Column(columnDefinition = "text")
    private String explanation;

    @Column(nullable = false)
    private Instant analyzedAt;

    @PrePersist
    void onCreate() {
        if (analyzedAt == null) {
            analyzedAt = Instant.now();
        }
    }
}
