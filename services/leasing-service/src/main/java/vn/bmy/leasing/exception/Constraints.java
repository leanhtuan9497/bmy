package vn.bmy.leasing.exception;

import java.sql.SQLException;

import org.postgresql.util.PSQLException;

/** Nhận diện ràng buộc cơ sở dữ liệu bị vi phạm theo tên ràng buộc, không theo loại ngoại lệ chung. */
public final class Constraints {

    /** {@code settlement_line} (V17): loại dòng nhập tay của quyết toán. */
    public static final String SETTLEMENT_LINE_TYPE = "settlement_line_type_ck";
    /** {@code settlement_line} (V17): dấu số tiền theo loại ({@code DAMAGE}, {@code PENALTY} dương; {@code REFUND} âm). */
    public static final String SETTLEMENT_LINE_SIGN = "settlement_line_sign_ck";
    /** {@code settlement_line} (V17): lý do bắt buộc với {@code REFUND}, {@code PENALTY}, {@code ADJUSTMENT}. */
    public static final String SETTLEMENT_LINE_REASON = "settlement_line_reason_ck";
    /** {@code meter_reading} (V16): mỗi hợp đồng một lần đọc trả phòng trên mỗi đồng hồ. */
    public static final String METER_READING_MOVE_OUT = "meter_reading_move_out_uq";
    /** {@code handover} (V15): mỗi hợp đồng một biên bản chính mỗi loại (nhận phòng, trả phòng). */
    public static final String HANDOVER_MAIN = "handover_main_uq";

    /** {@code opening_balance} (V20): cọc đang giữ không âm. */
    public static final String OPENING_BALANCE_DEPOSIT = "opening_balance_deposit_ck";
    /** {@code opening_balance} (V20): nợ tồn đầu kỳ không âm. */
    public static final String OPENING_BALANCE_DEBT = "opening_balance_debt_ck";
    /** {@code opening_balance} (V20): có nợ thì bắt buộc có diễn giải. */
    public static final String OPENING_BALANCE_DEBT_DESCRIPTION = "opening_balance_debt_description_ck";

    /** {@code stored_file} (V22): mỗi cơ sở tối đa một mẫu hợp đồng đã gắn. */
    public static final String CONTRACT_TEMPLATE_CURRENT = "stored_file_contract_template_uq";

    private Constraints() {
    }

    /** Tên ràng buộc của lỗi PostgreSQL trong chuỗi nguyên nhân của {@code e}; {@code null} nếu không có. */
    public static String nameOf(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof PSQLException psql && psql.getServerErrorMessage() != null) {
                return psql.getServerErrorMessage().getConstraint();
            }
            if (t instanceof SQLException sql && sql.getNextException() instanceof PSQLException next
                    && next.getServerErrorMessage() != null) {
                return next.getServerErrorMessage().getConstraint();
            }
        }
        return null;
    }

    /** {@code true} nếu {@code e} do vi phạm đúng ràng buộc tên {@code constraint}. */
    public static boolean is(Throwable e, String constraint) {
        return constraint.equals(nameOf(e));
    }
}
