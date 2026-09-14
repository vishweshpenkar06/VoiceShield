package com.voiceshield.repository;

import com.voiceshield.entity.VoiceProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface VoiceProfileRepository extends JpaRepository<VoiceProfile, UUID> {
}
