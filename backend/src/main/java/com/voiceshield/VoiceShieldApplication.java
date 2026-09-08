package com.voiceshield;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class VoiceShieldApplication {

    public static void main(String[] args) {
        SpringApplication.run(VoiceShieldApplication.class, args);
    }
}
