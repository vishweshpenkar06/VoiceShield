package com.voiceshield.repository;

import com.voiceshield.entity.Policy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import java.util.UUID;

public interface PolicyRepository extends JpaRepository<Policy, UUID> {

    @Query("SELECT p FROM Policy p WHERE p.isActive = true ORDER BY p.version DESC LIMIT 1")
    Optional<Policy> findActive();

    @Query("SELECT COALESCE(MAX(p.version), 0) FROM Policy p")
    int findMaxVersion();
}
