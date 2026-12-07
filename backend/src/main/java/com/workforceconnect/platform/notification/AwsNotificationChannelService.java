package com.workforceconnect.platform.notification;

import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

@Service
public class AwsNotificationChannelService {
    private final JdbcTemplate jdbc;
    private final ObjectProvider<SnsClient> snsProvider;
    private final boolean enabled;

    public AwsNotificationChannelService(JdbcTemplate jdbc,ObjectProvider<SnsClient> snsProvider,
            @Value("${workforceconnect.aws.enabled:false}") boolean enabled) {
        this.jdbc=jdbc; this.snsProvider=snsProvider; this.enabled=enabled;
    }

    public void deliver(UUID outboxId,UUID userId,String channel,String event) {
        if (!enabled) throw new IllegalStateException("AWS notification provider is disabled");
        SnsClient sns=snsProvider.getIfAvailable();
        if(sns==null) throw new IllegalStateException("AWS SNS client is unavailable");
        if("SMS".equals(channel)) {
            String phone=jdbc.query("""
                SELECT w.phone_e164 FROM worker_profiles w
                JOIN user_notification_preferences p ON p.user_id=w.user_id AND p.sms_enabled=TRUE
                WHERE w.user_id=? AND w.phone_verified_at IS NOT NULL AND w.status='ACTIVE'
                """,rs->rs.next()?rs.getString(1):null,userId);
            if(phone==null || phone.isBlank()) {
                record(outboxId,channel,"aws-sns","SKIPPED",null,"No verified phone number or SMS preference is disabled");
                return;
            }
            var response=sns.publish(PublishRequest.builder().phoneNumber(phone)
                .message("WorkforceConnect update: "+event+". Sign in to review.")
                .build());
            record(outboxId,channel,"aws-sns","SUCCEEDED",response.messageId(),null);
            return;
        }
        if("PUSH".equals(channel)) {
            List<String> endpoints=jdbc.query("""
                SELECT d.endpoint_arn FROM push_device_endpoints d
                JOIN user_notification_preferences p ON p.user_id=d.user_id AND p.push_enabled=TRUE
                WHERE d.user_id=? AND d.status='ACTIVE'
                """,(rs,n)->rs.getString(1),userId);
            if(endpoints.isEmpty()) {
                record(outboxId,channel,"aws-sns","SKIPPED",null,"No active push endpoint or push preference is disabled");
                return;
            }
            for(String endpoint:endpoints) {
                String escapedEvent=event.replace("\\\\","\\\\\\\\").replace("\\\"","\\\\\\\"");
                String platformPayload="{\\"default\\":\\"WorkforceConnect update: "+escapedEvent+
                    "\",\\"GCM\\":\\"{\\\\\\"notification\\\\\\":{\\\\\\"title\\\\\\":{0},\\\\\\"body\\\\\\":{1}}}\\"}";
                var response=sns.publish(PublishRequest.builder().targetArn(endpoint)
                    .message(platformPayload).messageStructure("json").build());
                record(outboxId,channel,"aws-sns","SUCCEEDED",response.messageId(),null);
            }
            return;
        }
        throw new IllegalArgumentException("Unsupported channel "+channel);
    }

    private void record(UUID id,String channel,String provider,String status,String messageId,String error) {
        jdbc.update("""
            INSERT INTO notification_delivery_attempts(outbox_id,channel,provider,status,provider_message_id,error_message)
            VALUES (?,?,?,?,?,?)
            """,id,channel,provider,status,messageId,error);
    }
}
