package com.workforceconnect.platform.identity;

import java.util.UUID;

/**
 * Marker principal created only by LocalSecurityConfig for local manual testing.
 * IdentityService never interprets a string subject as an assumed identity.
 */
public record LocalAssumedPrincipal(UUID userId) {}
