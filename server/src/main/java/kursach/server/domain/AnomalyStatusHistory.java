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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "anomaly_status_history")
@Getter
@Setter
@NoArgsConstructor
public class AnomalyStatusHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "anomaly_id", nullable = false)
    private Anomaly anomaly;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private Codes.AnomalyStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Codes.AnomalyStatus newStatus;

    @Column(columnDefinition = "text")
    private String note;

    private UUID changedBy;

    @Column(nullable = false)
    private Instant changedAt;

    @PrePersist
    void onCreate() {
        if (changedAt == null) {
            changedAt = Instant.now();
        }
    }
}
