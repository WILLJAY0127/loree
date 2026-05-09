package com.loree.platform;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class UserSettingJdbcRepository {

    private final JdbcTemplate jdbc;

    public UserSettingJdbcRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UserSettingRow> load() {
        return jdbc.query(
                """
                        SELECT retro_enabled, stats_enabled, inspection_day, updated_at
                          FROM user_setting
                         WHERE id = 1
                        """,
                rs -> {
                    if (!rs.next()) {
                        return Optional.<UserSettingRow>empty();
                    }
                    return Optional.of(new UserSettingRow(
                            rs.getBoolean("retro_enabled"),
                            rs.getBoolean("stats_enabled"),
                            rs.getString("inspection_day"),
                            rs.getTimestamp("updated_at").toInstant()));
                });
    }

    public void update(boolean retroEnabled, boolean statsEnabled, String inspectionDay) {
        jdbc.update("""
                        UPDATE user_setting
                           SET retro_enabled = ?,
                               stats_enabled = ?,
                               inspection_day = ?,
                               updated_at = ?
                         WHERE id = 1
                        """,
                retroEnabled,
                statsEnabled,
                inspectionDay,
                Timestamp.from(Instant.now()));
    }
}
