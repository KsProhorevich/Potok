package kursach.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "metric_buckets",
        uniqueConstraints = @UniqueConstraint(columnNames = {"metric_id", "bucket_start", "granularity_seconds"})
)
@Getter
@Setter
@NoArgsConstructor
public class MetricBucket {
    public static final int MINUTE = 60;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "metric_id", nullable = false)
    private ProcessMetric metric;

    @Column(nullable = false)
    private Instant bucketStart;

    @Column(nullable = false)
    private Integer granularitySeconds;

    @Column(nullable = false)
    private Integer sampleCount;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal sumValue;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal minValue;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal maxValue;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal avgValue;

    public BigDecimal representative() {
        Codes.AggregationType type = metric.getAggregation();
        return switch (type) {
            case SUM -> sumValue;
            case MIN -> minValue;
            case MAX -> maxValue;
            case AVG -> avgValue;
        };
    }

    public void addSample(BigDecimal value) {
        if (sampleCount == null || sampleCount == 0) {
            sampleCount = 1;
            sumValue = value;
            minValue = value;
            maxValue = value;
            avgValue = value;
            return;
        }
        sampleCount = sampleCount + 1;
        sumValue = sumValue.add(value);
        if (value.compareTo(minValue) < 0) {
            minValue = value;
        }
        if (value.compareTo(maxValue) > 0) {
            maxValue = value;
        }
        avgValue = sumValue.divide(BigDecimal.valueOf(sampleCount), 6, RoundingMode.HALF_UP);
    }
}
