package com.minibank.notification.adapter.out.jdbc;

import com.minibank.notification.application.port.out.ProcessedEventStore;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Repository
public class JdbcProcessedEventStore implements ProcessedEventStore {

    /**
     * ON CONFLICT DO NOTHING makes the check and the insert one atomic statement: two consumers handling
     * the same event at the same time cannot both get "1 row inserted". No SELECT-then-INSERT race.
     */
    private static final String INSERT_IF_ABSENT = """
            INSERT INTO processed_event (event_id, processed_at)
            VALUES (:eventId, :processedAt)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcProcessedEventStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean markProcessed(UUID eventId, Instant at) {
        int inserted = jdbc.update(INSERT_IF_ABSENT, new MapSqlParameterSource()
                .addValue("eventId", eventId)
                .addValue("processedAt", OffsetDateTime.ofInstant(at, ZoneOffset.UTC)));
        return inserted == 1;
    }
}
