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

    public void broadcast(UUID callId, String topic, Map<String, Object> payload) {
        String destination = "/topic/calls/" + callId + "/" + topic;
        try {
            messagingTemplate.convertAndSend(destination, payload);
        } catch (Exception e) {
            log.warn("Failed to broadcast to {}: {}", destination, e.getMessage());
        }
    }

    public void broadcastRisk(UUID callId, Map<String, Object> payload) {
        broadcast(callId, "risk", payload);
    }

    public void broadcastTranscript(UUID callId, Map<String, Object> payload) {
        broadcast(callId, "transcript", payload);
    }

    public void broadcastAlert(UUID callId, Map<String, Object> payload) {
        broadcast(callId, "alert", payload);
    }
}
