package vn.bmy.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

class SafeExceptionsTest {

    @Test
    void describeListsClassChainWithoutMessages() {
        var sql = new SQLException("Failing row contains (Nguyễn Văn A)", "23502");
        var wrapped = new IllegalStateException(new RuntimeException("bọc: " + sql.getMessage(), sql));
        assertThat(SafeExceptions.describe(wrapped))
                .isEqualTo("java.lang.IllegalStateException -> java.lang.RuntimeException"
                        + " -> java.sql.SQLException[SQLState=23502]")
                .doesNotContain("Nguyễn");
    }

    @Test
    void redactedKeepsClassNamesAndStackTraceButNoMessage() {
        var cause = new IllegalArgumentException("0909 123 456");
        var error = new IllegalStateException("khách Trần Thị B", cause);
        Throwable copy = SafeExceptions.redacted(error);
        assertThat(copy.getMessage()).isEqualTo("java.lang.IllegalStateException");
        assertThat(copy.getStackTrace()).isEqualTo(error.getStackTrace());
        assertThat(copy.getCause().getMessage()).isEqualTo("java.lang.IllegalArgumentException");
        assertThat(copy.getCause().getCause()).isNull();
    }

    @Test
    void describeIncludesConstraintNameButNotMessage() {
        var server = new ServerErrorMessage(
                "SERROR\0C23505\0Mduplicate key value violates unique constraint \"unit_code_uq\"\0"
                        + "DKey (code)=(SECRET) already exists.\0nunit_code_uq\0");
        var error = new PSQLException(server);
        assertThat(SafeExceptions.describe(error))
                .contains("unit_code_uq")
                .doesNotContain("SECRET");
    }

    @Test
    void selfReferencingChainTerminates() {
        var a = new RuntimeException("a");
        var b = new RuntimeException("b", a);
        a.initCause(b);
        assertThat(SafeExceptions.describe(b)).isEqualTo("java.lang.RuntimeException -> java.lang.RuntimeException");
        assertThat(SafeExceptions.redacted(b).getCause().getCause()).isNull();
    }
}
