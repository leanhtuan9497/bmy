package vn.bmy.common.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import vn.bmy.common.test.IntegrationTestBase;

class CommonMigrationIntegrationTest extends IntegrationTestBase {
    @Autowired JdbcTemplate jdbc;

    @Test
    void commonTablesHaveTheirOwnHistoryTable() {
        List<String> versions = jdbc.queryForList(
                "select version from flyway_common_history where success and version is not null order by installed_rank",
                String.class);
        assertThat(versions).contains("0.1");
        assertThat(jdbc.queryForObject("select to_regclass('outbox_event') is not null", Boolean.class)).isTrue();
    }

    @Test
    void serviceMigrationsStillStartAtV1AfterCommonRun() {
        // Lượt Flyway của dịch vụ chạy sau, trên schema đã có bảng chung: mốc 0 rồi V1 của dịch vụ.
        List<String> versions = jdbc.queryForList(
                "select version from flyway_schema_history where success and version is not null order by installed_rank",
                String.class);
        assertThat(versions).containsExactly("0", "1");
        Long commonFinishedFirst = jdbc.queryForObject("""
                select count(*) from flyway_common_history c, flyway_schema_history s
                where c.version = '0.1' and s.version = '1' and c.installed_on <= s.installed_on""", Long.class);
        assertThat(commonFinishedFirst).isEqualTo(1L);
    }
}
