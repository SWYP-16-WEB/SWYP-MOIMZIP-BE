package com.swyp.invite.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.mysql.MySQLContainer;

class SettlementReminderMigrationTest {
    @Test
    void V2는_기존예약과_발송기록을_보존하고_유형별_예약을_허용한다() throws Exception {
        try (var mysql = new MySQLContainer("mysql:8.4")) {
            mysql.start();
            Flyway.configure()
                    .dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                    .target("1")
                    .load()
                    .migrate();
            try (var connection =
                            DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
                    var sql = connection.createStatement()) {
                sql.executeUpdate("""
                        INSERT INTO events (id, host_code_hash, share_code, event_type, title, event_at, place, created_at, updated_at)
                        VALUES (1, 'migration-hash', 'migration-event', 'HOUSE_PARTY', '모임', '2027-01-16 18:30:00', '우리 집', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """);
                sql.executeUpdate("""
                        INSERT INTO reminders (id, event_id, remind_at, status, title, message)
                        VALUES (1, 1, '2027-01-16 17:00:00', 'PENDING', '기존 제목', '기존 본문')
                        """);
                sql.executeUpdate(
                        "INSERT INTO rsvps (id, event_id, name, attendance, created_at) VALUES (1, 1, '응답자', 'ATTENDING', CURRENT_TIMESTAMP)");
                sql.executeUpdate(
                        "INSERT INTO reminder_deliveries (reminder_id, rsvp_id, status) VALUES (1, 1, 'PENDING')");
                Flyway.configure()
                        .dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                        .load()
                        .migrate();
                try (var row = sql.executeQuery("SELECT type, title, message FROM reminders WHERE id = 1")) {
                    assertThat(row.next()).isTrue();
                    assertThat(row.getString("type")).isEqualTo("EVENT");
                    assertThat(row.getString("title")).isEqualTo("기존 제목");
                    assertThat(row.getString("message")).isEqualTo("기존 본문");
                }
                sql.executeUpdate("""
                        INSERT INTO reminders (event_id, type, remind_at, status, title, message)
                        VALUES (1, 'SETTLEMENT', '2027-01-17 10:00:00', 'PENDING', '정산', '정산 본문')
                        """);
                assertThatThrownBy(() -> sql.executeUpdate("""
                        INSERT INTO reminders (event_id, type, remind_at, status, title, message)
                        VALUES (1, 'SETTLEMENT', '2027-01-17 11:00:00', 'PENDING', '중복', '중복')
                        """)).isInstanceOf(SQLException.class);
                try (var row = sql.executeQuery("SELECT COUNT(*) FROM reminder_deliveries WHERE reminder_id = 1")) {
                    assertThat(row.next()).isTrue();
                    assertThat(row.getInt(1)).isEqualTo(1);
                }
            }
        }
    }
}
