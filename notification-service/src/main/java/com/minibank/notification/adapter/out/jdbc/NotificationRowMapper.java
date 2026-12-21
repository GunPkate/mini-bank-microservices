package com.minibank.notification.adapter.out.jdbc;

import com.minibank.notification.domain.Notification;
import com.minibank.notification.domain.NotificationType;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;

/** One row of `notification` -> domain record. Column names are spelled out: no reflection, no surprises. */
public class NotificationRowMapper implements RowMapper<Notification> {

    @Override
    public Notification mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Notification(
                rs.getObject("id", UUID.class),
                rs.getObject("event_id", UUID.class),
                rs.getObject("transfer_id", UUID.class),
                rs.getString("account_no"),
                NotificationType.valueOf(rs.getString("type")),
                rs.getBigDecimal("amount"),
                rs.getString("message"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
