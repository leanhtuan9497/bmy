package vn.bmy.common.logging;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Mô tả một ngoại lệ cho log mà không chép thông điệp của nó.
 *
 * <p>Thông điệp ngoại lệ có thể mang dữ liệu: PostgreSQL chép cả dòng vi phạm ràng buộc vào
 * {@code Failing row contains (...)} (tên, địa chỉ, điện thoại), Jackson chép một mảnh thân tin, và mọi ngoại lệ bọc
 * ngoài ({@code new RuntimeException(cause)}) lặp lại thông điệp của nguyên nhân. Vì vậy log chỉ được ghi chuỗi tên lớp
 * theo thứ tự bọc ngoài vào trong, cộng {@code SQLState} và tên ràng buộc của {@link SQLException} (mã do PostgreSQL
 * đặt, không phải dữ liệu).
 */
public final class SafeExceptions {

    /** Giới hạn độ sâu chuỗi nguyên nhân, phòng vòng lặp. */
    private static final int MAX_DEPTH = 16;

    private SafeExceptions() {
    }

    /**
     * Chuỗi tên lớp từ ngoài vào trong, ví dụ
     * {@code org.springframework.dao.DataIntegrityViolationException -> org.postgresql.util.PSQLException[SQLState=23505, constraint=uk_owner_name]}.
     */
    public static String describe(Throwable error) {
        if (error == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = error;
        int depth = 0;
        while (current != null && seen.add(current) && depth++ < MAX_DEPTH) {
            if (!out.isEmpty()) {
                out.append(" -> ");
            }
            out.append(single(current));
            current = current.getCause();
        }
        return out.toString();
    }

    /**
     * Bản sao của chuỗi ngoại lệ giữ tên lớp và vết gọi (stack trace) nhưng thay thông điệp bằng {@link #single}, để
     * ghi log kèm vết gọi khi cần chẩn đoán lỗi không mong muốn.
     */
    public static Throwable redacted(Throwable error) {
        if (error == null) {
            return null;
        }
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        return copy(error, seen, 0);
    }

    private static RedactedException copy(Throwable error, Set<Throwable> seen, int depth) {
        seen.add(error);
        Throwable cause = error.getCause();
        RedactedException causeCopy = cause != null && !seen.contains(cause) && depth + 1 < MAX_DEPTH
                ? copy(cause, seen, depth + 1)
                : null;
        RedactedException result = new RedactedException(single(error), causeCopy);
        result.setStackTrace(error.getStackTrace());
        return result;
    }

    /** Tên lớp của một tầng, cộng {@code SQLState} và tên ràng buộc nếu là {@link SQLException}. */
    static String single(Throwable error) {
        String name = error.getClass().getName();
        if (!(error instanceof SQLException sql)) {
            return name;
        }
        StringBuilder out = new StringBuilder(name).append("[SQLState=").append(sql.getSQLState());
        String constraint = constraintName(sql);
        if (constraint != null) {
            out.append(", constraint=").append(constraint);
        }
        return out.append(']').toString();
    }

    /**
     * Tên ràng buộc của {@code org.postgresql.util.PSQLException}, đọc bằng phản chiếu vì trình điều khiển PostgreSQL
     * chỉ có lúc chạy ở dịch vụ, không có lúc biên dịch thư viện.
     */
    private static String constraintName(SQLException sql) {
        try {
            Method serverMessage = sql.getClass().getMethod("getServerErrorMessage");
            Object message = serverMessage.invoke(sql);
            if (message == null) {
                return null;
            }
            Object constraint = message.getClass().getMethod("getConstraint").invoke(message);
            return constraint instanceof String text ? text : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Một tầng của bản sao đã che: thông điệp là tên lớp gốc, vết gọi là vết gọi gốc. */
    static final class RedactedException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        RedactedException(String description, Throwable cause) {
            super(description, cause, false, true);
        }

        @Override
        public String toString() {
            return getMessage();
        }
    }
}
