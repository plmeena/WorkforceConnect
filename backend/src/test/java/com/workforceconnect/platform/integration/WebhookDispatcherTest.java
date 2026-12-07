package com.workforceconnect.platform.integration;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WebhookDispatcherTest {
    @Test
    void rejectsNonHttpsAndCustomPorts() {
        assertThrows(IllegalArgumentException.class,
            () -> WebhookDispatcher.validatePublicHttpsUrl("http://hooks.example.com/event",Set.of("hooks.example.com")));
        assertThrows(IllegalArgumentException.class,
            () -> WebhookDispatcher.validatePublicHttpsUrl("https://hooks.example.com:8443/event",Set.of("hooks.example.com")));
    }
    @Test
    void rejectsHostsOutsideExplicitAllowlistBeforeDnsResolution() {
        assertThrows(IllegalArgumentException.class,
            () -> WebhookDispatcher.validatePublicHttpsUrl("https://attacker.example/event",Set.of("hooks.example.com")));
    }
    @Test
    void rejectsIpLiteralTargets() {
        assertThrows(IllegalArgumentException.class,
            () -> WebhookDispatcher.validatePublicHttpsUrl("https://127.0.0.1/event",Set.of("127.0.0.1")));
    }
}
