package com.voiceshield.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class VoiceProfileService {

    private static final Logger log = LoggerFactory.getLogger(VoiceProfileService.class);

    private final AiServiceClient aiServiceClient;

    public VoiceProfileService(AiServiceClient aiServiceClient) {
        this.aiServiceClient = aiServiceClient;
    }

    public double[] extractEmbedding(String audioBase64) {
        log.info("Extracting embedding for voice profile enrollment");
        return aiServiceClient.extractEmbedding(audioBase64);
    }
}
