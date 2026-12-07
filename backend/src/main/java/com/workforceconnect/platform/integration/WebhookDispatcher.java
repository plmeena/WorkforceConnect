package com.workforceconnect.platform.integration;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;

@Component
public class WebhookDispatcher {
    private static final Logger log=LoggerFactory.getLogger(WebhookDispatcher.class);
    private final JdbcTemplate jdbc;
    private final ObjectProvider<SecretsManagerClient> secrets;
    private final boolean enabled;
    private final int batchSize;
    private final Set<String> allowedHosts;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NEVER).build();

    public WebhookDispatcher(JdbcTemplate jdbc,ObjectProvider<SecretsManagerClient> secrets,
            @Value("${workforceconnect.webhooks.enabled:false}") boolean enabled,
            @Value("${workforceconnect.webhooks.batch-size:20}") int batchSize,
            @Value("${workforceconnect.webhooks.allowed-hosts:}") String allowedHosts) {
        this.jdbc=jdbc;this.secrets=secrets;this.enabled=enabled;this.batchSize=Math.max(1,Math.min(batchSize,100));
        this.allowedHosts=Arrays.stream(allowedHosts.split(",")).map(String::trim).map(String::toLowerCase).filter(v->!v.isBlank()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Scheduled(fixedDelayString="${workforceconnect.webhooks.poll-interval-ms:10000}")
    public void dispatch() {
        if(!enabled)return;
        List<Map<String,Object>> candidates=jdbc.query("""
            SELECT s.id AS subscription_id,s.target_url,s.secret_reference,
                   o.id AS outbox_id,o.event_type,o.aggregate_type,o.aggregate_id,
                   o.payload::text AS payload,o.created_at
            FROM webhook_subscriptions s
            JOIN notification_outbox o ON o.tenant_id=s.tenant_id
              AND s.event_types @> ARRAY[o.event_type]::text[]
            LEFT JOIN webhook_delivery_attempts d
              ON d.subscription_id=s.id AND d.outbox_id=o.id
            WHERE s.status='ACTIVE'
              AND (d.id IS NULL OR (d.status='FAILED' AND d.next_attempt_at<=now() AND d.attempts<8)
                   OR (d.status='PROCESSING' AND d.attempted_at<now()-interval '5 minutes' AND d.attempts<8))
            ORDER BY o.created_at,s.created_at
            LIMIT ?
            """,(rs,n)->{
                Map<String,Object> m=new HashMap<>();
                m.put("subscriptionId",rs.getObject("subscription_id",UUID.class));
                m.put("url",rs.getString("target_url"));m.put("secret",rs.getString("secret_reference"));
                m.put("outboxId",rs.getObject("outbox_id",UUID.class));m.put("event",rs.getString("event_type"));
                m.put("aggregateType",rs.getString("aggregate_type"));m.put("aggregateId",rs.getObject("aggregate_id",UUID.class));
                m.put("payload",rs.getString("payload"));m.put("createdAt",rs.getTimestamp("created_at").toInstant().toString());
                return m;
            },batchSize);
        for(Map<String,Object> item:candidates) deliver(item);
    }

    private void deliver(Map<String,Object> item) {
        UUID subscription=(UUID)item.get("subscriptionId"),outbox=(UUID)item.get("outboxId");
        UUID attempt=jdbc.query("""
            INSERT INTO webhook_delivery_attempts(subscription_id,outbox_id,status,attempts)
            VALUES (?,?,'PROCESSING',1)
            ON CONFLICT(subscription_id,outbox_id) DO UPDATE SET status='PROCESSING',
                attempts=webhook_delivery_attempts.attempts+1,attempted_at=now()
            WHERE (webhook_delivery_attempts.status='FAILED' AND webhook_delivery_attempts.next_attempt_at<=now()
                    OR webhook_delivery_attempts.status='PROCESSING' AND webhook_delivery_attempts.attempted_at<now()-interval '5 minutes')
              AND webhook_delivery_attempts.attempts<8
            RETURNING id
            """,rs->rs.next()?rs.getObject(1,UUID.class):null,subscription,outbox);
        if(attempt==null)return;
        Integer httpStatus=null;String error=null;
        try {
            URI uri=validatePublicHttpsUrl((String)item.get("url"),allowedHosts);
            SecretsManagerClient secretsClient=secrets.getIfAvailable();
            if(secretsClient==null)throw new IllegalStateException("AWS Secrets Manager is not enabled");
            String secret=secretsClient.getSecretValue(GetSecretValueRequest.builder()
                .secretId((String)item.get("secret")).build()).secretString();
            String body="{\"id\":\""+outbox+"\",\"event\":\""+item.get("event")+
                "\",\"aggregateType\":\""+item.get("aggregateType")+"\",\"aggregateId\":\""+
                item.get("aggregateId")+"\",\"createdAt\":\""+item.get("createdAt")+
                "\",\"payload\":"+item.get("payload")+"}";
            String signature=hmac(secret,body);
            HttpRequest request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8))
                .header("Content-Type","application/json").header("X-WorkforceConnect-Event",(String)item.get("event"))
                .header("X-WorkforceConnect-Delivery",outbox.toString())
                .header("X-WorkforceConnect-Signature","sha256="+signature)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<Void> response=client.send(request,HttpResponse.BodyHandlers.discarding());
            httpStatus=response.statusCode();
            if(httpStatus<200 || httpStatus>=300)throw new IllegalStateException("Webhook returned HTTP "+httpStatus);
            jdbc.update("UPDATE webhook_delivery_attempts SET status='SUCCEEDED',http_status=?,error_message=NULL WHERE id=?",httpStatus,attempt);
        } catch(Exception ex) {
            error=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();
            int count=jdbc.queryForObject("SELECT attempts FROM webhook_delivery_attempts WHERE id=?",Integer.class,attempt);
            long delay=Math.min(3600L,15L*(1L<<Math.min(count-1,8)));
            jdbc.update("""
                UPDATE webhook_delivery_attempts SET status='FAILED',http_status=?,error_message=?,
                    next_attempt_at=now()+(? * interval '1 second') WHERE id=?
                """,httpStatus,error.substring(0,Math.min(2000,error.length())),delay,attempt);
            log.warn("Webhook delivery failed subscription={} outbox={} reason={}",subscription,outbox,error);
        }
    }

    public static URI validatePublicHttpsUrl(String value,Set<String> allowedHosts) throws Exception {
        URI uri=URI.create(value);
        if(!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null
                || (uri.getPort()!=-1 && uri.getPort()!=443) || uri.getFragment()!=null)
            throw new IllegalArgumentException("Webhook URL must be HTTPS on port 443 without user info or fragments");
        if(allowedHosts==null || !allowedHosts.contains(uri.getHost().toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Webhook host is not on the configured host allowlist");
        if(isIpLiteral(uri.getHost()))throw new IllegalArgumentException("IP-literal webhook hosts are not allowed");
        for(InetAddress address:InetAddress.getAllByName(uri.getHost())) {
            if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()
                    ||address.isSiteLocalAddress()||address.isMulticastAddress())
                throw new IllegalArgumentException("Webhook host resolves to a non-public IP address");
        }
        return uri;
    }
    private static boolean isIpLiteral(String host) {
        return host.matches("[0-9.]+") || host.contains(":");
    }
    private static String hmac(String secret,String body) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
