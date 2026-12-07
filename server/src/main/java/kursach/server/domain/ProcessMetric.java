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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "process_metrics", uniqueConstraints = @UniqueConstraint(columnNames = {"process_id", "code"}))
@Getter
@Setter
@NoArgsConstructor
public class ProcessMetric {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "process_id", nullable = false)
    private BusinessProcess process;

    @Column(nullable = false, length = 64)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(nullable = false, length = 32)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Codes.ValueKind valueKind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Codes.AggregationType aggregation;

    @Column(precision = 18, scale = 6)
    private BigDecimal expectedMin;

    @Column(precision = 18, scale = 6)
    private BigDecimal expectedMax;

    @Column(precision = 18, scale = 6)
    private BigDecimal targetValue;

    @Column(nullable = false, length = 64)
    private String algorithm;

    @Column(nullable = false, precision = 8, scale = 3)
    private BigDecimal sensitivity;

    @Column(nullable = false)
    private Integer windowSize;

    @Column(nullable = false)
    private Integer minObservations;

    @Column(nullable = false, precision = 8, scale = 3)
    private BigDecimal warningThreshold;

    @Column(nullable = false, precision = 8, scale = 3)
    private BigDecimal criticalThreshold;
}
