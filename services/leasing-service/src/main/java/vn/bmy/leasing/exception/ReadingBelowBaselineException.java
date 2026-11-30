package vn.bmy.leasing.exception;

import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;

/**
 * 400 {@code READING_DECREASED} khi gom đầu vào của bản tính kỳ: chỉ số đã lưu của một lần đọc kỳ nhỏ hơn mốc trước
 * hiện tại của nó (lượng dùng tính từ chỉ số sẽ âm). Tính lại trả lỗi này nguyên văn ({@code detail} nêu mã phòng); chốt
 * kỳ bắt nó và đưa phòng vào {@code PERIOD_NOT_READY} ({@link #getUnitCode()}, {@link #getReason()}).
 */
public class ReadingBelowBaselineException extends DomainException {

    public static final String CODE = "READING_DECREASED";

    private final String unitCode;
    private final String reason;

    /**
     * @param unitCode mã phòng (có thể null nếu phòng không còn trong bản sao)
     * @param reason   lý do ngắn, tiếng Việt, ví dụ "Chỉ số điện kỳ 11/2026 nhỏ hơn mốc trước"
     */
    public ReadingBelowBaselineException(String unitCode, String reason) {
        super(HttpStatus.BAD_REQUEST, CODE, "Phòng " + unitCode + ": " + reason
                + ". Sửa chỉ số của kỳ đó trước khi tính.");
        this.unitCode = unitCode;
        this.reason = reason;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public String getReason() {
        return reason;
    }
}
