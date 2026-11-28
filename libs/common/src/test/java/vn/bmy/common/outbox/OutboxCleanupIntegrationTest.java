package vn.bmy.common.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import vn.bmy.common.test.IntegrationTestBase;

class OutboxCleanupIntegrationTest extends IntegrationTestBase {
    @Autowired OutboxCleanup cleanup;
    @Autowired JdbcTemplate jdbc;

    @Test
    void deletesOnlyRowsSentMoreThanSevenDaysAgo() {
        UUID sentLongAgo = insert("now() - interval '8 days'", "now() - interval '8 days'");
        UUID sentRecently = insert("now() - interval '8 days'", "now() - interval '6 days'");
        UUID neverSent = insert("now() - interval '30 days'", "null");

        assertThat(cleanup.deleteSentOlderThanSevenDays()).isEqualTo(1);

        List<UUID> remaining = jdbc.queryForList("select id from outbox_event", UUID.class);
        assertThat(remaining).containsExactlyInAnyOrder(sentRecently, neverSent).doesNotContain(sentLongAgo);
    }

    private UUID insert(String occurredAt, String sentAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into outbox_event (id, routing_key, payload, occurred_at, sent_at) values (?, 'x', '{}'::jsonb, "
                + occurredAt + ", " + sentAt + ")", id);
        return id;
    }
}
