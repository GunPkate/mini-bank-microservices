package com.minibank.notification.adapter.out.jdbc;

import com.minibank.notification.application.port.out.NotificationRepository;
import com.minibank.notification.domain.Notification;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** Driven adapter: NamedParameterJdbcTemplate, bind parameters only (never string-concatenated SQL). */
@Repository
public class JdbcNotificationRepository implements NotificationRepository {

    private static final String INSERT = """
            INSERT INTO notification (id, event_id, transfer_id, account_no, type, amount, message, created_at)
            VALUES (:id, :eventId, :transferId, :accountNo, :type, :amount, :message, :createdAt)
            """;

    private static final String FIND_LATEST = """
            SELECT id, event_id, transfer_id, account_no, type, amount, message, created_at
            FROM notification
            WHERE account_no = :accountNo
            ORDER BY created_at DESC
            LIMIT :limit
            """;

    private static final NotificationRowMapper ROW_MAPPER = new NotificationRowMapper();

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcNotificationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void saveAll(List<Notification> notifications) {
        if (notifications.isEmpty()) {
            return;
        }
        SqlParameterSource[] batch = notifications.stream().map(n -> new MapSqlParameterSource()
                        .addValue("id", n.id())
                        .addValue("eventId", n.eventId())
                        .addValue("transferId", n.transferId())
                        .addValue("accountNo", n.accountNo())
                        .addValue("type", n.type().name())
                        .addValue("amount", n.amount())
                        .addValue("message", n.message())
                        .addValue("createdAt", OffsetDateTime.ofInstant(n.createdAt(), ZoneOffset.UTC)))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate(INSERT, batch);
    }

    @Override
    public List<Notification> findLatestByAccountNo(String accountNo, int limit) {
        return jdbc.query(FIND_LATEST,
                new MapSqlParameterSource().addValue("accountNo", accountNo).addValue("limit", limit),
                ROW_MAPPER);
    }
}
