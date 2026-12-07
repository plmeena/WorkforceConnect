package com.workforceconnect.platform.notification;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Map;
import java.util.UUID;
import com.workforceconnect.platform.identity.IdentityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class NotificationPreferenceControllerTest {
    private JdbcTemplate jdbc;
    private IdentityService identity;
    private NotificationPreferenceController controller;
    private Authentication authentication;
    private UUID userId;

    @BeforeEach
    void setUp() {
        jdbc=mock(JdbcTemplate.class);
        identity=mock(IdentityService.class);
        authentication=mock(Authentication.class);
        userId=UUID.randomUUID();
        when(identity.resolveOrCreate(authentication)).thenReturn(userId);
        controller=new NotificationPreferenceController(jdbc,identity);
    }

    @Test
    void omittedPreferencesRetainSecureAndUsefulDefaults() {
        Map<String,Object> result=controller.update(authentication,
            new NotificationPreferenceController.PreferenceRequest(null,null,null,null,null));

        assertEquals(true,result.get("emailEnabled"));
        assertEquals(false,result.get("smsEnabled"));
        assertEquals(false,result.get("pushEnabled"));
        assertEquals(true,result.get("inAppEnabled"));
        assertEquals("UTC",result.get("timezone"));
        verify(jdbc).update(anyString(),eq(userId),eq(true),eq(false),eq(false),eq(true),eq("UTC"));
    }

    @Test
    void explicitOptOutIsPersisted() {
        Map<String,Object> result=controller.update(authentication,
            new NotificationPreferenceController.PreferenceRequest(false,true,true,false,"America/Chicago"));

        assertEquals(false,result.get("emailEnabled"));
        assertEquals(true,result.get("smsEnabled"));
        assertEquals(true,result.get("pushEnabled"));
        assertEquals(false,result.get("inAppEnabled"));
        assertEquals("America/Chicago",result.get("timezone"));
        verify(jdbc).update(anyString(),eq(userId),eq(false),eq(true),eq(true),eq(false),eq("America/Chicago"));
    }

    @Test
    void invalidTimeZoneIsRejectedBeforePersistence() {
        assertThrows(java.time.DateTimeException.class,()->controller.update(authentication,
            new NotificationPreferenceController.PreferenceRequest(true,false,false,true,"Not/AZone")));
        verify(jdbc,never()).update(anyString(),any(Object[].class));
    }
}
