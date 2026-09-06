package com.voiceshield.repository;

import com.voiceshield.entity.TranscriptSegment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface TranscriptSegmentRepository extends JpaRepository<TranscriptSegment, UUID> {
    List<TranscriptSegment> findByCallIdOrderByStartTs(UUID callId);
}
