package vn.bmy.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;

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
    void selfReferencingChainTerminates() {
        var a = new RuntimeException("a");
        var b = new RuntimeException("b", a);
        a.initCause(b);
        assertThat(SafeExceptions.describe(b)).isEqualTo("java.lang.RuntimeException -> java.lang.RuntimeException");
        assertThat(SafeExceptions.redacted(b).getCause().getCause()).isNull();
    }
}
