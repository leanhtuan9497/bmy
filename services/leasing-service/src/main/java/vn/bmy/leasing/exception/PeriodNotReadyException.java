package vn.bmy.leasing.exception;

import java.util.List;

import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.ProblemHandler.FieldViolation;

/**
 * 409 {@code PERIOD_NOT_READY}: kỳ chưa chốt được (Q-22, Q-55). {@code detail} nêu tối đa 10 mã phòng; danh sách đầy
 * đủ ở {@code errors[{field, message}]} ({@code field} là mã phòng, {@code message} là lý do), do
 * {@link PeriodNotReadyHandler} ghi.
 */
public class PeriodNotReadyException extends DomainException {

    public static final String CODE = "PERIOD_NOT_READY";

    private final transient List<FieldViolation> errors;

    public PeriodNotReadyException(String detail, List<FieldViolation> errors) {
        super(HttpStatus.CONFLICT, CODE, detail);
        this.errors = List.copyOf(errors);
    }

    public List<FieldViolation> getErrors() {
        return errors;
    }
}
