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
        name = "stream_events",
        uniqueConstraints = @UniqueConstraint(columnNames = {"source_id", "external_id"})
)
@Getter
@Setter
@NoArgsConstructor
public class StreamEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 128)
    private String externalId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_id", nullable = false)
    private DataSourceEntity source;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "process_id", nullable = false)
    private BusinessProcess process;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "metric_id", nullable = false)
    private ProcessMetric metric;

    @Column(nullable = false)
    private Instant eventTime;

    @Column(nullable = false, length = 64)
    private String eventType;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal numericValue;

    @Column(length = 32)
    private String unit;

    @Column(columnDefinition = "text")
    private String attributes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Codes.ProcessingStatus processingStatus;

    @Column(nullable = false)
    private boolean anomalous;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
