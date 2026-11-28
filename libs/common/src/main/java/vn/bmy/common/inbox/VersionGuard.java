package vn.bmy.common.inbox;

/**
 * Quy tắc bỏ sự kiện cũ theo {@code aggregateVersion}.
 *
 * <p>Bên nhận giữ bản sao của một đối tượng phải lưu {@code aggregateVersion} cùng bản sao, và gọi
 * {@link #isStale} trước khi ghi: {@code true} thì bỏ qua sự kiện.
 */
public final class VersionGuard {

    private VersionGuard() {
    }

    /**
     * Sự kiện có cũ hơn bản đang giữ không.
     *
     * @param incomingVersion {@code aggregateVersion} của sự kiện vừa đến
     * @param storedVersion   {@code aggregateVersion} của bản sao đang giữ; {@code null} khi chưa có bản sao
     * @return {@code true} khi đã có bản sao và {@code incomingVersion < storedVersion}. Bằng nhau không phải là cũ:
     *         đó là sự kiện phát lại, ghi đè lại vô hại.
     */
    public static boolean isStale(long incomingVersion, Long storedVersion) {
        return storedVersion != null && incomingVersion < storedVersion;
    }
}
