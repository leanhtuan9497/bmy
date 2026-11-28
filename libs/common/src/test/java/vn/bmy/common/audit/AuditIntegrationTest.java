package vn.bmy.common.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import vn.bmy.common.test.IntegrationTestBase;

/** {@link Auditable} tự điền bốn cột kiểm toán, người ghi lấy từ mã đăng nhập hoặc {@code system}. */
class AuditIntegrationTest extends IntegrationTestBase {
    @Autowired AuditedThingRepository things;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clearTable() {
        jdbc.update("delete from audited_thing");
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createFillsAllFourColumnsFromCurrentUser() {
        signIn("user-1");
        Instant before = Instant.now();

        AuditedThing saved = things.saveAndFlush(new AuditedThing("Phòng 101"));

        Map<String, Object> row = jdbc.queryForMap("select * from audited_thing where id = ?", saved.getId());
        assertThat(row.get("created_by")).isEqualTo("user-1");
        assertThat(row.get("updated_by")).isEqualTo("user-1");
        assertThat(row.get("created_at")).isNotNull();
        assertThat(saved.getCreatedAt()).isAfterOrEqualTo(before.minusSeconds(1));
        assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
        assertThat(row.get("name")).isEqualTo("Phòng 101");
    }

    @Test
    void withoutUserTheWriterIsSystem() {
        AuditedThing saved = things.saveAndFlush(new AuditedThing("Tự động"));

        assertThat(saved.getCreatedBy()).isEqualTo("system");
        assertThat(saved.getUpdatedBy()).isEqualTo("system");
    }

    @Test
    void updateChangesUpdatedFieldsOnly() throws InterruptedException {
        signIn("user-1");
        AuditedThing saved = things.saveAndFlush(new AuditedThing("Cũ"));
        Instant createdAt = saved.getCreatedAt();
        Thread.sleep(5);

        signIn("user-2");
        AuditedThing loaded = things.findById(saved.getId()).orElseThrow();
        loaded.rename("Mới");
        AuditedThing updated = things.saveAndFlush(loaded);

        assertThat(updated.getCreatedBy()).isEqualTo("user-1");
        assertThat(updated.getUpdatedBy()).isEqualTo("user-2");
        assertThat(updated.getUpdatedAt()).isAfter(createdAt);
        Map<String, Object> row = jdbc.queryForMap("select created_by, updated_by from audited_thing where id = ?", saved.getId());
        assertThat(row).containsEntry("created_by", "user-1").containsEntry("updated_by", "user-2");
    }

    private static void signIn(String subject) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(subject).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
