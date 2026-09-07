package com.voiceshield.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

class PolicyEngineServiceTest {

    private PolicyEngineService service;

    @BeforeEach
    void setUp() {
        service = new PolicyEngineService();
    }

    @Test
    void lowRisk_allows() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("ALLOW", service.decide(10, false, thresholds));
    }

    @Test
    void guarded_monitors() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("MONITOR", service.decide(30, false, thresholds));
    }

    @Test
    void elevated_warns() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("WARN", service.decide(50, false, thresholds));
    }

    @Test
    void high_verifies() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("VERIFY", service.decide(70, false, thresholds));
    }

    @Test
    void critical_escalates() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("ESCALATE", service.decide(85, false, thresholds));
    }

    @Test
    void sensitiveIntentForcesVerify() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        // Risk score 30 (MONITOR) but sensitive intent fired
        assertEquals("VERIFY", service.decide(30, true, thresholds));
    }

    @Test
    void sensitiveIntentForcesVerifyEvenLow() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        // Risk score 5 (LOW) but sensitive intent fired
        assertEquals("VERIFY", service.decide(5, true, thresholds));
    }

    @Test
    void boundaryExactAllowToMonitor() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("ALLOW", service.decide(19, false, thresholds));
        assertEquals("MONITOR", service.decide(20, false, thresholds));
    }

    @Test
    void boundaryExactMonitorToWarn() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("MONITOR", service.decide(39, false, thresholds));
        assertEquals("WARN", service.decide(40, false, thresholds));
    }

    @Test
    void boundaryExactWarnToVerify() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("WARN", service.decide(59, false, thresholds));
        assertEquals("VERIFY", service.decide(60, false, thresholds));
    }

    @Test
    void boundaryExactVerifyToEscalate() {
        PolicyEngineService.Thresholds thresholds = defaultThresholds();
        assertEquals("VERIFY", service.decide(79, false, thresholds));
        assertEquals("ESCALATE", service.decide(80, false, thresholds));
    }

    @Test
    void customThresholds_workedExample() {
        // Masterplan §3.4 thresholds
        PolicyEngineService.Thresholds t = new PolicyEngineService.Thresholds();
        t.allow = 20;
        t.monitor = 40;
        t.warn = 60;
        t.verify = 80;

        assertEquals("ALLOW", service.decide(10, false, t));
        assertEquals("MONITOR", service.decide(25, false, t));
        assertEquals("WARN", service.decide(45, false, t));
        assertEquals("VERIFY", service.decide(65, false, t));
        assertEquals("ESCALATE", service.decide(85, false, t));
    }

    private PolicyEngineService.Thresholds defaultThresholds() {
        PolicyEngineService.Thresholds t = new PolicyEngineService.Thresholds();
        t.allow = 20;
        t.monitor = 40;
        t.warn = 60;
        t.verify = 80;
        return t;
    }
}
