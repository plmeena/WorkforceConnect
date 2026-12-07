package com.workforceconnect.platform.notification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import com.workforceconnect.platform.identity.IdentityService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

@RestController
@RequestMapping("/api/v1/workers/me/phone-verification")
public class PhoneVerificationController {
    private final JdbcTemplate jdbc;private final IdentityService identity;
    private final ObjectProvider<SnsClient> snsProvider;private final boolean awsEnabled;private final String pepper;
    private final SecureRandom random=new SecureRandom();
    public PhoneVerificationController(JdbcTemplate jdbc,IdentityService identity,ObjectProvider<SnsClient> snsProvider,
            @Value("${workforceconnect.aws.enabled:false}") boolean awsEnabled,
            @Value("${workforceconnect.phone-verification.pepper:}") String pepper){
        this.jdbc=jdbc;this.identity=identity;this.snsProvider=snsProvider;this.awsEnabled=awsEnabled;this.pepper=pepper;
    }
    public record VerifyRequest(String code){}

    @PostMapping
    @Transactional
    public Map<String,Object> request(Authentication auth) throws Exception {
        UUID user=identity.resolveOrCreate(auth);
        UUID worker=jdbc.query("""
            SELECT id FROM worker_profiles WHERE user_id=? AND status='ACTIVE' FOR UPDATE
            """,rs->rs.next()?rs.getObject(1,UUID.class):null,user);
        if(worker==null)throw new IllegalStateException("An active worker profile is required");
        String phone=jdbc.query("SELECT phone_e164 FROM worker_profiles WHERE id=?",rs->rs.next()?rs.getString(1):null,worker);
        if(phone==null||!phone.matches("^\\+[1-9][0-9]{7,14}$"))
            throw new IllegalArgumentException("Set a valid E.164 phone number in your worker profile first");
        Integer recent=jdbc.queryForObject("""
            SELECT COUNT(*) FROM worker_phone_verification_challenges
            WHERE worker_id=? AND created_at>now()-interval '60 seconds'
            """,Integer.class,worker);
        if(recent!=null&&recent>0)throw new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,"Wait 60 seconds before requesting another code");
        if(!awsEnabled||snsProvider.getIfAvailable()==null||pepper.isBlank())
            throw new IllegalStateException("Phone verification provider is not configured");
        String code=String.format("%06d",random.nextInt(1_000_000));
        String hash=hash(worker,phone,code);
        jdbc.update("""
            INSERT INTO worker_phone_verification_challenges(worker_id,phone_e164,code_hash,expires_at,attempts,created_at,consumed_at)
            VALUES (?,?,?,now()+interval '10 minutes',0,now(),NULL)
            ON CONFLICT(worker_id) DO UPDATE SET phone_e164=EXCLUDED.phone_e164,code_hash=EXCLUDED.code_hash,
                expires_at=EXCLUDED.expires_at,attempts=0,created_at=now(),consumed_at=NULL
            """,worker,phone,hash);
        snsProvider.getObject().publish(PublishRequest.builder().phoneNumber(phone)
            .message("Your WorkforceConnect verification code is "+code+". It expires in 10 minutes.")
            .build());
        return Map.of("sent",true,"destination",mask(phone),"expiresInSeconds",600);
    }

    @PostMapping("/confirm")
    @Transactional(noRollbackFor=IllegalArgumentException.class)
    public Map<String,Object> confirm(Authentication auth,@RequestBody VerifyRequest request) throws Exception {
        UUID user=identity.resolveOrCreate(auth);
        UUID worker=jdbc.query("""
            SELECT id FROM worker_profiles WHERE user_id=? AND status='ACTIVE'
            """,rs->rs.next()?rs.getObject(1,UUID.class):null,user);
        if(worker==null)throw new IllegalStateException("An active worker profile is required");
        if(request.code()==null||!request.code().matches("^[0-9]{6}$"))
            throw new IllegalArgumentException("Verification code must contain six digits");
        Map<String,Object> challenge=jdbc.query("""
            SELECT phone_e164,code_hash,expires_at,attempts,consumed_at
            FROM worker_phone_verification_challenges WHERE worker_id=? FOR UPDATE
            """,rs->rs.next()?Map.of("phone",rs.getString(1),"hash",rs.getString(2),
                "expires",rs.getTimestamp(3).toInstant(),"attempts",rs.getInt(4),
                "consumed",rs.getTimestamp(5)==null?"":rs.getTimestamp(5).toInstant().toString()):null,worker);
        if(challenge==null||!((String)challenge.get("consumed")).isBlank()
                ||!((Instant)challenge.get("expires")).isAfter(Instant.now()))
            throw new IllegalStateException("Verification challenge is missing or expired");
        if(((Number)challenge.get("attempts")).intValue()>=5)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS);
        String expected=hash(worker,(String)challenge.get("phone"),request.code());
        if(!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                ((String)challenge.get("hash")).getBytes(StandardCharsets.UTF_8))){
            jdbc.update("UPDATE worker_phone_verification_challenges SET attempts=attempts+1 WHERE worker_id=?",worker);
            throw new IllegalArgumentException("Verification code is incorrect");
        }
        int updated=jdbc.update("""
            UPDATE worker_profiles SET phone_verified_at=now(),updated_at=now()
            WHERE id=? AND phone_e164=?
            """,worker,challenge.get("phone"));
        if(updated==0)throw new IllegalStateException("Phone number changed; request a new verification code");
        jdbc.update("UPDATE worker_phone_verification_challenges SET consumed_at=now() WHERE worker_id=?",worker);
        return Map.of("verified",true,"phone",mask((String)challenge.get("phone")));
    }
    private String hash(UUID worker,String phone,String code)throws Exception{
        String source=worker+":"+phone+":"+code+":"+pepper;
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8)));
    }
    private String mask(String phone){return phone.length()<5?"****":phone.substring(0,Math.min(3,phone.length()))+"****"+phone.substring(phone.length()-2);}
}
