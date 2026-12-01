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
        /**
         * {@code _rels/.rels} không trỏ phần chính tới {@code word/document.xml}, hoặc loại nội dung của phần đó không
         * phải tài liệu Word (ví dụ mẫu {@code .dotx} đổi đuôi).
         */
        NOT_DOCUMENT,
        /** Có {@code vbaProject.bin}, {@code vbaData.xml} hoặc loại nội dung có macro ({@code macroEnabled}, {@code vbaProject}). */
        MACRO_ENABLED,
        /** Quan hệ {@code TargetMode="External"} không phải liên kết ({@code hyperlink}): mẫu đính kèm, ảnh liên kết, khung... */
        EXTERNAL_RELATIONSHIP,
        /** Đối tượng OLE, gói nhúng, ActiveX, {@code altChunk}, hoặc trường DDE, DDEAUTO, INCLUDEPICTURE, INCLUDETEXT, IMPORT. */
        ACTIVE_CONTENT,
        /** Quá 2.000 mục trong zip. */
        TOO_MANY_ENTRIES,
        /** Quá 20 MB sau giải nén (đếm byte thật khi đọc), hoặc một phần được tìm chỗ điền quá 5 MB. */
        TOO_LARGE,
        /** Tên mục có {@code ..}, đường dẫn tuyệt đối, ổ đĩa hay ký tự điều khiển. */
        UNSAFE_ENTRY_NAME,
        /** Hai mục trùng tên (không phân biệt hoa thường). */
        DUPLICATE_ENTRY,
        /** Một phần XML có khai báo {@code DOCTYPE}. */
        DOCTYPE,
        /** Một phần XML hỏng, hoặc lồng quá 100 tầng. */
        INVALID_XML,
        /** Phần chứa chỗ điền không mã hóa UTF-8. */
        UNSUPPORTED_ENCODING,
        /** {@code fill} trên mẫu có chỗ điền không điền được hoặc sai dạng. */
        UNFILLABLE_PLACEHOLDER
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
