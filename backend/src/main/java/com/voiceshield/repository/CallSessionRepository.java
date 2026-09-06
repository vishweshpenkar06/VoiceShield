package com.voiceshield.repository;

import com.voiceshield.entity.CallSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface CallSessionRepository extends JpaRepository<CallSession, UUID> {
}
