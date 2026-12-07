package com.workforceconnect.platform.notification;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class NotificationOutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxDispatcher.class);
    private final JdbcTemplate jdbc;
    private final AwsNotificationChannelService awsChannels;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String fromAddress;
    private final boolean enabled;
    private final int batchSize;
    private final int maxAttempts;

    public NotificationOutboxDispatcher(JdbcTemplate jdbc, AwsNotificationChannelService awsChannels, ObjectProvider<JavaMailSender> mailSender,
            @Value("${workforceconnect.notifications.email-from:no-reply@workforceconnect.invalid}") String fromAddress,
            @Value("${workforceconnect.notifications.enabled:false}") boolean enabled,
            @Value("${workforceconnect.notifications.batch-size:25}") int batchSize,
            @Value("${workforceconnect.notifications.max-attempts:8}") int maxAttempts) {
        this.jdbc=jdbc; this.awsChannels=awsChannels; this.mailSender=mailSender; this.fromAddress=fromAddress;
        this.enabled=enabled; this.batchSize=Math.max(1,Math.min(batchSize,200));
        this.maxAttempts=Math.max(1,Math.min(maxAttempts,20));
    }

    @Scheduled(fixedDelayString="${workforceconnect.notifications.poll-interval-ms:5000}")
    public void dispatch() {
        if (!enabled) return;
        List<Map<String,Object>> rows = claim();
        for (Map<String,Object> row : rows) deliver(row);
    }

    public List<Map<String,Object>> claim() {
        return jdbc.query("""
            WITH picked AS (
              SELECT id FROM notification_outbox
              WHERE ((status IN ('PENDING','FAILED') AND available_at <= now())
                  OR (status='PROCESSING' AND locked_at < now()-interval '5 minutes'))
                AND attempts < ?
              ORDER BY available_at, created_at
              FOR UPDATE SKIP LOCKED LIMIT ?
            )
            UPDATE notification_outbox o
            SET status='PROCESSING', locked_at=now(), attempts=attempts+1, updated_at=now()
            FROM picked WHERE o.id=picked.id
            RETURNING o.id,o.tenant_id,o.recipient_user_id,o.event_type,o.aggregate_type,
                      o.aggregate_id,o.payload::text AS payload,
                      CASE WHEN COALESCE(p.email_enabled,TRUE) THEN 'EMAIL'
                           WHEN COALESCE(p.sms_enabled,FALSE) AND w.phone_verified_at IS NOT NULL THEN 'SMS'
                           WHEN COALESCE(p.push_enabled,FALSE) AND EXISTS
                             (SELECT 1 FROM push_device_endpoints pd WHERE pd.user_id=o.recipient_user_id AND pd.status='ACTIVE')
                           THEN 'PUSH' ELSE 'IN_APP' END AS delivery_channel,o.attempts
            FROM notification_outbox o
            LEFT JOIN user_notification_preferences p ON p.user_id=o.recipient_user_id
            LEFT JOIN worker_profiles w ON w.user_id=o.recipient_user_id
            WHERE o.id IN (SELECT id FROM picked)
            """, (rs,n) -> Map.of("id",rs.getObject("id",UUID.class),
                "recipient",rs.getObject("recipient_user_id",UUID.class),
                "event",rs.getString("event_type"),"payload",rs.getString("payload"),
                "channel",rs.getString("delivery_channel"),"attempts",rs.getInt("attempts")), maxAttempts,batchSize);
    }

    private void deliver(Map<String,Object> row) {
        UUID id=(UUID)row.get("id"), recipient=(UUID)row.get("recipient");
        String channel=(String)row.get("channel");
        try {
            if ("IN_APP".equals(channel)) {
                recordAttempt(id,channel,"in-app","SKIPPED",null,"In-app inbox UI is not yet implemented");
                finish(id,"SENT",null,0);
                return;
            }
            if ("SMS".equals(channel) || "PUSH".equals(channel)) {
                awsChannels.deliver(id,recipient,channel,(String)row.get("event"));
                finish(id,"SENT",null,0);
                return;
            }
            if (!"EMAIL".equals(channel)) throw new UnsupportedOperationException(
                "No provider adapter is configured for channel " + channel);
            JavaMailSender sender=mailSender.getIfAvailable();
            if (sender==null) throw new IllegalStateException("SMTP mail sender is not configured");
            Map<String,Object> user=jdbc.query("""
                SELECT u.email,u.display_name,COALESCE(p.email_enabled,TRUE) AS enabled
                FROM platform_users u LEFT JOIN user_notification_preferences p ON p.user_id=u.id
                WHERE u.id=?
                """, rs -> rs.next()?Map.of("email",rs.getString("email")==null?"":rs.getString("email"),
                    "name",rs.getString("display_name")==null?"there":rs.getString("display_name"),
                    "enabled",rs.getBoolean("enabled")):null,recipient);
            if (user==null || !Boolean.TRUE.equals(user.get("enabled")) || ((String)user.get("email")).isBlank()) {
                recordAttempt(id,channel,"smtp","SKIPPED",null,"Recipient has no email address or disabled email notifications");
                finish(id,"SENT",null,0);
                return;
            }
            SimpleMailMessage message=new SimpleMailMessage();
            message.setFrom(fromAddress); message.setTo((String)user.get("email"));
            message.setSubject("WorkforceConnect: " + row.get("event"));
            message.setText("Hello " + user.get("name") + ",\n\nThere is an update to your WorkforceConnect activity (" +
                row.get("event") + "). Sign in to WorkforceConnect to review the details.\n\nWorkforceConnect");
            sender.send(message);
            recordAttempt(id,channel,"smtp","SUCCEEDED",null,null);
            finish(id,"SENT",null,0);
        } catch (Exception ex) {
            String error=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();
            recordAttempt(id,channel,"EMAIL".equals(channel)?"smtp":"aws-sns","FAILED",null,error);
            int attempts=(Integer)row.get("attempts");
            if(attempts>=maxAttempts) finish(id,"FAILED",error,0);
            else {
                long delay=Math.min(3600L, 15L * (1L << Math.min(attempts-1,8)));
                finish(id,"FAILED",error,delay);
            }
            log.warn("Notification delivery failed for outbox {}: {}",id,error);
        }
    }

    private void recordAttempt(UUID id,String channel,String provider,String status,String messageId,String error) {
        jdbc.update("""
            INSERT INTO notification_delivery_attempts(outbox_id,channel,provider,status,provider_message_id,error_message)
            VALUES (?,?,?,?,?,?)
            """,id,channel,provider,status,messageId,error==null?null:error.substring(0,Math.min(2000,error.length())));
    }
    private void finish(UUID id,String status,String error,long delaySeconds) {
        jdbc.update("""
            UPDATE notification_outbox SET status=?,last_error=?,locked_at=NULL,
              processed_at=CASE WHEN ? IN ('SENT','FAILED') AND ?=0 THEN now() ELSE NULL END,
              available_at=CASE WHEN ?>0 THEN now()+(? * interval '1 second') ELSE available_at END,
              updated_at=now() WHERE id=? AND status='PROCESSING'
            """,status,error,status,delaySeconds,delaySeconds,delaySeconds,id);
    }
}
