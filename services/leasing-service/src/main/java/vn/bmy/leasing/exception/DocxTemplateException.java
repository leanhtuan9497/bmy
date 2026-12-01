package vn.bmy.leasing.exception;

/**
 * Tệp mẫu DOCX bị từ chối (kế hoạch 2e, việc 5). {@link #reason()} là mã lý do ổn định, để tầng API đổi thành mã lỗi
 * {@code problem+json} mà không phải đọc thông báo.
 */
public class DocxTemplateException extends IllegalArgumentException {

    /** Mã lý do từ chối. */
    public enum Reason {
        /** Không phải tệp zip đọc được (rỗng, hỏng, cụt). */
        NOT_ZIP,
        /** Zip không có {@code word/document.xml}. */
        MISSING_DOCUMENT,
        /** Có {@code vbaProject.bin} hoặc loại nội dung có macro ({@code macroEnabled}). */
        MACRO_ENABLED,
        /** Quá 2.000 mục trong zip. */
        TOO_MANY_ENTRIES,
        /** Quá 20 MB sau giải nén (đếm byte thật khi đọc). */
        TOO_LARGE,
        /** Tên mục có {@code ..}, đường dẫn tuyệt đối, ổ đĩa hay ký tự điều khiển. */
        UNSAFE_ENTRY_NAME,
        /** Hai mục trùng tên. */
        DUPLICATE_ENTRY,
        /** Một phần XML có khai báo {@code DOCTYPE}. */
        DOCTYPE,
        /** Một phần XML hỏng. */
        INVALID_XML,
        /** Phần chứa chỗ điền không mã hóa UTF-8. */
        UNSUPPORTED_ENCODING
    }

    private final Reason reason;

    public DocxTemplateException(Reason reason, String detail) {
        super("Mẫu DOCX không hợp lệ (" + reason.name() + "): " + detail);
        this.reason = reason;
    }

    public DocxTemplateException(Reason reason, String detail, Throwable cause) {
        this(reason, detail);
        initCause(cause);
    }

    public Reason reason() {
        return reason;
    }
}
