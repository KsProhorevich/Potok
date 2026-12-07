package kursach.server.repository;

import kursach.server.domain.BusinessProcess;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BusinessProcessRepository extends JpaRepository<BusinessProcess, UUID> {
    Optional<BusinessProcess> findByCode(String code);

    boolean existsByCode(String code);
}
