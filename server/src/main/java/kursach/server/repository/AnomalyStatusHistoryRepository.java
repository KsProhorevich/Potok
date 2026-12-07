package kursach.server.repository;

import kursach.server.domain.AnomalyStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AnomalyStatusHistoryRepository extends JpaRepository<AnomalyStatusHistory, UUID> {
    List<AnomalyStatusHistory> findByAnomaly_IdOrderByChangedAtAsc(UUID anomalyId);
}
