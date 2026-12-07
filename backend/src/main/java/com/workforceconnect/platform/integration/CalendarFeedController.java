package com.workforceconnect.platform.integration;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.workforceconnect.platform.identity.IdentityService;

@RestController
public class CalendarFeedController {
    private final JdbcTemplate jdbc;private final IdentityService identity;
    private final SecureRandom random=new SecureRandom();
    public CalendarFeedController(JdbcTemplate jdbc,IdentityService identity){this.jdbc=jdbc;this.identity=identity;}
    public record FeedResponse(String url,String warning){}

    @PostMapping("/api/v1/workers/me/calendar-feed")
    public FeedResponse create(Authentication auth) throws Exception {
        UUID user=identity.resolveOrCreate(auth);
        UUID worker=jdbc.query("SELECT id FROM worker_profiles WHERE user_id=? AND status='ACTIVE'",
            rs->rs.next()?rs.getObject(1,UUID.class):null,user);
        if(worker==null)throw new IllegalStateException("An active worker profile is required");
        String token=randomToken();
        String hash=sha256(token);
        jdbc.update("UPDATE calendar_feed_tokens SET status='REVOKED' WHERE worker_id=? AND status='ACTIVE'",worker);
        jdbc.update("INSERT INTO calendar_feed_tokens(worker_id,token_hash) VALUES (?,?)",worker,hash);
        return new FeedResponse("/api/v1/calendar/"+token,
            "This private URL grants read-only access to your shift calendar. Treat it like a password.");
    }

    @DeleteMapping("/api/v1/workers/me/calendar-feed")
    public Map<String,Object> revoke(Authentication auth) {
        UUID user=identity.resolveOrCreate(auth);
        int n=jdbc.update("""
            UPDATE calendar_feed_tokens SET status='REVOKED'
            WHERE worker_id=(SELECT id FROM worker_profiles WHERE user_id=?) AND status='ACTIVE'
            """,user);
        return Map.of("revoked",n>0);
    }

    @GetMapping(value="/api/v1/calendar/{token}",produces="text/calendar")
    public ResponseEntity<String> feed(@PathVariable String token) throws Exception {
        if(token.length()<40 || token.length()>100)throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        String hash=sha256(token);
        UUID worker=jdbc.query("""
            UPDATE calendar_feed_tokens SET last_accessed_at=now()
            WHERE token_hash=? AND status='ACTIVE'
            RETURNING worker_id
            """,rs->rs.next()?rs.getObject(1,UUID.class):null,hash);
        if(worker==null)throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        List<Map<String,Object>> events=jdbc.query("""
            SELECT a.id,a.starts_at,a.ends_at,d.role_title,e.display_name AS employer,l.name AS location_name,
                   d.timezone
            FROM shift_assignments a
            JOIN shift_demands d ON d.id=a.shift_demand_id
            JOIN employer_accounts e ON e.id=d.employer_id
            JOIN employer_locations l ON l.id=d.location_id
            WHERE a.worker_id=? AND a.status IN ('CONFIRMED','COMPLETED')
              AND a.ends_at >= now()-interval '30 days' AND a.starts_at < now()+interval '365 days'
            ORDER BY a.starts_at
            """,(rs,n)->{
                Map<String,Object> m=new HashMap<>();m.put("id",rs.getObject("id",UUID.class));
                m.put("start",rs.getTimestamp("starts_at").toInstant());m.put("end",rs.getTimestamp("ends_at").toInstant());
                m.put("role",rs.getString("role_title"));m.put("employer",rs.getString("employer"));
                m.put("location",rs.getString("location_name"));m.put("timezone",rs.getString("timezone"));return m;
            },worker);
        StringBuilder ics=new StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//WorkforceConnect//Shift Calendar//EN\r\nCALSCALE:GREGORIAN\r\nMETHOD:PUBLISH\r\n");
        for(Map<String,Object> e:events){
            ics.append("BEGIN:VEVENT\r\nUID:").append(e.get("id")).append("@workforceconnect\r\n");
            ics.append("DTSTAMP:").append(format(Instant.now())).append("\r\n");
            ics.append("DTSTART:").append(format((Instant)e.get("start"))).append("\r\n");
            ics.append("DTEND:").append(format((Instant)e.get("end"))).append("\r\n");
            ics.append("SUMMARY:").append(escape(e.get("role")+" - "+e.get("employer"))).append("\r\n");
            ics.append("LOCATION:").append(escape(e.get("location")+" ("+e.get("timezone")+")")).append("\r\n");
            ics.append("END:VEVENT\r\n");
        }
        ics.append("END:VCALENDAR\r\n");
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/calendar"))
            .header(HttpHeaders.CACHE_CONTROL,"no-store").body(ics.toString());
    }
    private String randomToken(){byte[] b=new byte[32];random.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    private String sha256(String value)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
    private String format(Instant value){return DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(java.time.ZoneOffset.UTC).format(value);}
    private String escape(Object value){return value.toString().replace("\\","\\\\").replace(";","\\;").replace(",","\\,").replace("\n","\\n").replace("\r","");}
}
