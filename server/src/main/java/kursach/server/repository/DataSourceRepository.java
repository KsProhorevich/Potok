package kursach.server.repository;

import kursach.server.domain.DataSourceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DataSourceRepository extends JpaRepository<DataSourceEntity, UUID> {
    Optional<DataSourceEntity> findByCode(String code);

    boolean existsByCode(String code);
}
