package com.voiceshield.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class WebSocketService {

    private static final Logger log = LoggerFactory.getLogger(WebSocketService.class);
    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void broadcastRisk(UUID callId, Map<String, Object> riskPayload) {
        String destination = "/topic/calls/" + callId + "/risk";
        try {
            messagingTemplate.convertAndSend(destination, riskPayload);
        } catch (Exception e) {
            log.warn("Failed to broadcast risk to {}: {}", destination, e.getMessage());
        }
    }

    public void broadcastTranscript(UUID callId, Map<String, Object> transcriptPayload) {
        String destination = "/topic/calls/" + callId + "/transcript";
        try {
            messagingTemplate.convertAndSend(destination, transcriptPayload);
        } catch (Exception e) {
            log.warn("Failed to broadcast transcript to {}: {}", destination, e.getMessage());
        }
    }

    public void broadcastAlert(UUID callId, Map<String, Object> alertPayload) {
        String destination = "/topic/calls/" + callId + "/alert";
        try {
            messagingTemplate.convertAndSend(destination, alertPayload);
        } catch (Exception e) {
            log.warn("Failed to broadcast alert to {}: {}", destination, e.getMessage());
        }
    }
}
