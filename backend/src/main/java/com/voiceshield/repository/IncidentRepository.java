package com.voiceshield.repository;

import com.voiceshield.entity.Incident;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {
    List<Incident> findByCallId(UUID callId);
    List<Incident> findAllByOrderByCreatedAtDesc();
}
