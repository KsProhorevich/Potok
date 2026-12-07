package kursach.server.repository;

import kursach.server.domain.Codes;
import kursach.server.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Short> {
    Optional<Role> findByCode(Codes.RoleCode code);
}
