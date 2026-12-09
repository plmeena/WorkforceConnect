package com.workforceconnect.platform.admin;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Provisions the synthetic administrator only when the isolated local profile is active. */
@Component
@Profile("local")
public class LocalAdminBootstrap {
    private final JdbcTemplate jdbc;
    public LocalAdminBootstrap(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @EventListener(ApplicationReadyEvent.class)
    public void provisionLocalAdministrator() {
        jdbc.update("""
            INSERT INTO platform_users (oidc_issuer, oidc_subject, email, display_name)
            VALUES ('unknown', 'local-dev-user', 'local-dev@workforceconnect.test', 'Local Developer')
            ON CONFLICT (oidc_issuer, oidc_subject) DO NOTHING
            """);
        jdbc.update("""
            INSERT INTO platform_admins (user_id)
            SELECT id FROM platform_users
            WHERE oidc_issuer = 'unknown' AND oidc_subject = 'local-dev-user'
            ON CONFLICT (user_id) DO NOTHING
            """);
    }
}
