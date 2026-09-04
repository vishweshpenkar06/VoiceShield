# VoiceShield

VoiceShield is a defensive, browser-local demonstration console for detecting synthetic voice impersonation.

## Simulation contract

The deterministic engine derives five factors and computes the raw score as their weighted sum: Synthetic Voice Risk 30%, Speaker Identity Mismatch 25%, Replay Attack Score 15%, Social-Engineering Intent Severity 20%, and Context Risk Flag 10%. The displayed EWMA uses `score = previous * (1 - 0.4) + raw * 0.4` every 2 seconds.

Policy thresholds are ALLOW below 40, WARN at 40, VERIFY at 60, and BLOCK at 85. Verification automatically opens at 60; failed callback/OTP verification hard-locks the session to BLOCK. The demo does not record raw audio or call external services: oscilloscope, STT, alerts, and incidents are simulated locally so it remains free to run.

Scenarios: GENUINE, URGENT, CLONED_ATTACK, CASUAL_CLONE, and OUTAGE. Model labels represent integration seams for RawNet2, ECAPA-TDNN, and faster-whisper.
