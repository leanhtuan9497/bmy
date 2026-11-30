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
