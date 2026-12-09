package com.workforceconnect;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class PostgresMigrationSmokeTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "CI", matches = "true")
    void allVersionedMigrationsApplyToCleanPostgres() {
        String url=required("DATABASE_URL");
        String username=required("DATABASE_USERNAME");
        String password=required("DATABASE_PASSWORD");
        Flyway flyway=Flyway.configure()
            .dataSource(url,username,password)
            .locations("classpath:db/migration")
            .load();
        var result=flyway.migrate();
        assertTrue(result.success);
        flyway.validate();
        assertTrue(flyway.info().current().getVersion().getVersion().equals("10"));
    }

    private String required(String name) {
        String value=System.getenv(name);
        if(value==null || value.isBlank()) throw new IllegalStateException(name+" must be set in CI");
        return value;
    }
}
