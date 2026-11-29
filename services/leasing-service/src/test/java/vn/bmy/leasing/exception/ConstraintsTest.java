package vn.bmy.leasing.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataIntegrityViolationException;

class ConstraintsTest {

    private static DataIntegrityViolationException violation(String constraint) {
        ServerErrorMessage message = new ServerErrorMessage("SERROR\0C23505\0Mduplicate\0n" + constraint + "\0");
        return new DataIntegrityViolationException("x", new PSQLException(message));
    }

    @Test void readsConstraintNameThroughCauseChain() {
        assertThat(Constraints.nameOf(violation("fee_item_name_uq"))).isEqualTo("fee_item_name_uq");
        assertThat(Constraints.is(violation("fee_item_name_uq"), "fee_item_name_uq")).isTrue();
    }

    @Test void otherConstraintIsNotMatched() {
        assertThat(Constraints.is(violation("fee_rate_price_ck"), "fee_item_name_uq")).isFalse();
        assertThat(Constraints.is(violation("fee_rate_price_ck"), "fee_rate_date_uq")).isFalse();
    }

    @Test void noPostgresCauseGivesNull() {
        assertThat(Constraints.nameOf(new RuntimeException("x"))).isNull();
        assertThat(Constraints.is(new RuntimeException("x"), "a")).isFalse();
    }
}
