package com.workforceconnect.platform.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

class IdentityServiceTest {

    @Test
    void resolvesOidcIdentityUsingIssuerAndSubjectRatherThanEmail() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        IdentityService service = new IdentityService(jdbc);
        Authentication authentication = mock(Authentication.class);
        OidcUser principal = mock(OidcUser.class);
        UUID internalUserId = UUID.randomUUID();
        URI issuer = URI.create("https://login.example.test/tenant-a");

        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getName()).thenReturn("not-the-stable-identity-key");
        when(authentication.getPrincipal()).thenReturn(principal);
        when(principal.getIssuer()).thenReturn(issuer);
        when(principal.getSubject()).thenReturn("subject-123");
        when(principal.getEmail()).thenReturn("same-email@example.test");
        when(principal.getFullName()).thenReturn("Example User");
        doReturn(internalUserId).when(jdbc).queryForObject(
            anyString(), eq(UUID.class), any(Object[].class));

        UUID result = service.resolveOrCreate(authentication);

        assertEquals(internalUserId, result);
        verify(jdbc).queryForObject(
            org.mockito.ArgumentMatchers.contains("ON CONFLICT (oidc_issuer, oidc_subject)"),
            eq(UUID.class),
            eq(issuer.toString()),
            eq("subject-123"),
            eq("same-email@example.test"),
            eq("Example User"));
    }
}
