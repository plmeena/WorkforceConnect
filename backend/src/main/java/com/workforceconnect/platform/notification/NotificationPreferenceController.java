package com.workforceconnect.platform.notification;

import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users/me/notification-preferences")
public class NotificationPreferenceController {
    private final JdbcTemplate jdbc;
    private final com.workforceconnect.platform.identity.IdentityService identity;

    public NotificationPreferenceController(JdbcTemplate jdbc,
            com.workforceconnect.platform.identity.IdentityService identity) {
        this.jdbc=jdbc;
        this.identity=identity;
    }

    public record PreferenceRequest(Boolean emailEnabled, Boolean smsEnabled,
            Boolean pushEnabled, Boolean inAppEnabled, @Size(max=100) String timezone) {}

    @GetMapping
    public Map<String,Object> get(Authentication auth) {
        UUID user=identity.resolveOrCreate(auth);
        return jdbc.query("""
            SELECT email_enabled,sms_enabled,push_enabled,in_app_enabled,
                   quiet_hours_start,quiet_hours_end,timezone
            FROM user_notification_preferences WHERE user_id=?
            """,rs->rs.next()?Map.of("emailEnabled",rs.getBoolean(1),"smsEnabled",rs.getBoolean(2),
                "pushEnabled",rs.getBoolean(3),"inAppEnabled",rs.getBoolean(4),
                "quietHoursStart",rs.getObject(5)==null?"":rs.getObject(5).toString(),
                "quietHoursEnd",rs.getObject(6)==null?"":rs.getObject(6).toString(),
                "timezone",rs.getString(7)):Map.of("emailEnabled",true,"smsEnabled",false,
                    "pushEnabled",false,"inAppEnabled",true,"timezone","UTC"),user);
    }

    @PutMapping
    public Map<String,Object> update(Authentication auth,@Valid @RequestBody PreferenceRequest body) {
        UUID user=identity.resolveOrCreate(auth);
        boolean email=body.emailEnabled()==null || body.emailEnabled();
        boolean sms=Boolean.TRUE.equals(body.smsEnabled());
        boolean push=Boolean.TRUE.equals(body.pushEnabled());
        boolean inApp=body.inAppEnabled()==null || body.inAppEnabled();
        String zone=body.timezone()==null || body.timezone().isBlank()?"UTC":body.timezone();
        try { ZoneId.of(zone); }
        catch (java.time.DateTimeException ex) { throw new IllegalArgumentException("Invalid IANA time zone: " + zone); }
        jdbc.update("""
            INSERT INTO user_notification_preferences(user_id,email_enabled,sms_enabled,push_enabled,in_app_enabled,timezone)
            VALUES (?,?,?,?,?,?)
            ON CONFLICT(user_id) DO UPDATE SET email_enabled=EXCLUDED.email_enabled,
              sms_enabled=EXCLUDED.sms_enabled,push_enabled=EXCLUDED.push_enabled,
              in_app_enabled=EXCLUDED.in_app_enabled,timezone=EXCLUDED.timezone,updated_at=now()
            """,user,email,sms,push,inApp,zone);
        return Map.of("updated",true,"emailEnabled",email,"smsEnabled",sms,
            "pushEnabled",push,"inAppEnabled",inApp,"timezone",zone);
    }
}
