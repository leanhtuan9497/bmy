package vn.bmy.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import vn.bmy.common.test.IntegrationTestBase;

class InboxCleanupIntegrationTest extends IntegrationTestBase {
    @Autowired InboxCleanup cleanup;
    @Autowired JdbcTemplate jdbc;

    @Test
    void deletesOnlyMarksOlderThanThirtyDays() {
        UUID old = insert("now() - interval '31 days'");
        UUID recent = insert("now() - interval '29 days'");

        assertThat(cleanup.deleteOlderThanThirtyDays()).isEqualTo(1);

        List<UUID> remaining = jdbc.queryForList("select event_id from processed_event", UUID.class);
        assertThat(remaining).containsExactly(recent).doesNotContain(old);
    }

    private UUID insert(String processedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into processed_event (event_id, consumer, processed_at) values (?, 'c', " + processedAt + ")", id);
        return id;
    }
}
