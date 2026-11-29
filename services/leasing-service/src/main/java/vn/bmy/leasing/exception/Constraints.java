package vn.bmy.leasing.exception;

import java.sql.SQLException;

import org.postgresql.util.PSQLException;

/** Nhận diện ràng buộc cơ sở dữ liệu bị vi phạm theo tên ràng buộc, không theo loại ngoại lệ chung. */
public final class Constraints {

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
