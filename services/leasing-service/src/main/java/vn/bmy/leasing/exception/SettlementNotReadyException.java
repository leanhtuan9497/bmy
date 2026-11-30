package vn.bmy.leasing.exception;

import java.util.List;

import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.dto.SettlementResponse.Blocker;

/**
 * 409 {@code SETTLEMENT_NOT_READY}: chưa chốt (hoặc chưa tính lại) được quyết toán (Q-29; kế hoạch 2d, việc 7).
 * {@code detail} nêu các mã; danh sách đầy đủ ở {@code errors[{code, message}]}, cùng dạng với {@code blockers} của xem
 * trước, do {@link SettlementNotReadyHandler} ghi.
 */
public class SettlementNotReadyException extends DomainException {

    public static final String CODE = "SETTLEMENT_NOT_READY";

    private final transient List<Blocker> errors;

    public SettlementNotReadyException(String detail, List<Blocker> errors) {
        super(HttpStatus.CONFLICT, CODE, detail);
        this.errors = List.copyOf(errors);
    }

    public List<Blocker> getErrors() {
        return errors;
    }
}
