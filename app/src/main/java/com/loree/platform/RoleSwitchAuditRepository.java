package com.loree.platform;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class RoleSwitchAuditRepository {

    private final JdbcTemplate jdbc;

    public RoleSwitchAuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(String fromRoleOrNull, String toRole) {
        jdbc.update("""
                        INSERT INTO role_switch_audit (from_role, to_role, switched_at)
                        VALUES (?, ?, ?)
                        """,
                fromRoleOrNull,
                toRole,
                Timestamp.from(Instant.now()));
    }
}
