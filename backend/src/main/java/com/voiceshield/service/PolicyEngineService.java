package com.voiceshield.service;

import org.springframework.stereotype.Service;

@Service
public class PolicyEngineService {

    public static class Thresholds {
        public int allow;
        public int monitor;
        public int warn;
        public int verify;
    }

    /**
     * Determine the policy action based on risk score and whether a sensitive intent fired.
     *
     * Policy rules (from masterplan §3.4):
     * - risk < allow → ALLOW
     * - allow ≤ risk < monitor → MONITOR
     * - monitor ≤ risk < warn → WARN
     * - warn ≤ risk < verify, OR any sensitive-intent tag fired → VERIFY
     * - risk ≥ verify → ESCALATE + BLOCK
     */
    public String decide(int riskScore, boolean sensitiveIntentFired, Thresholds thresholds) {
        if (sensitiveIntentFired && riskScore < thresholds.verify) {
            return "VERIFY";
        }

        if (riskScore >= thresholds.verify) {
            return "ESCALATE";
        }
        if (riskScore >= thresholds.warn) {
            return "VERIFY";
        }
        if (riskScore >= thresholds.monitor) {
            return "WARN";
        }
        if (riskScore >= thresholds.allow) {
            return "MONITOR";
        }
        return "ALLOW";
    }
}
