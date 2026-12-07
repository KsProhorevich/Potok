package kursach.server.repository;

import kursach.server.domain.Codes;
import kursach.server.domain.UserAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    @EntityGraph(attributePaths = "role")
    Optional<UserAccount> findByEmail(String email);

    @EntityGraph(attributePaths = "role")
    @Query("select u from UserAccount u")
    Page<UserAccount> findPage(Pageable pageable);

    boolean existsByEmail(String email);

    long countByRole_Code(Codes.RoleCode code);
}
