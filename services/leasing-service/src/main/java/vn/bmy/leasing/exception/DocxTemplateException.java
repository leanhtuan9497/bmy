package vn.bmy.leasing.exception;

import java.util.Objects;

/**
 * Tệp mẫu DOCX bị từ chối (kế hoạch 2e, việc 5). {@link #reason()} là mã lý do ổn định; {@link #detailKind()} và
 * {@link #detail()} nói cụ thể cái gì bị từ chối (ví dụ quan hệ {@code attachedTemplate}, trường {@code MERGEFIELD},
 * mục {@code word/vbaProject.bin}, giới hạn {@code 5 MB}), để tầng API chọn lời nhắn mà không phải đọc thông báo.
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
        /**
         * Quan hệ hoặc trường {@code HYPERLINK} trỏ ra ngoài tệp mà không phải liên kết {@code http}, {@code https},
         * {@code mailto}, {@code tel}: mẫu đính kèm, ảnh liên kết, khung, tài liệu con, đường dẫn tệp...
         */
        EXTERNAL_RELATIONSHIP,
        /**
         * Đối tượng OLE, gói nhúng (kể cả biểu đồ Word), ActiveX, {@code altChunk}, trộn thư, trường không nằm trong
         * danh sách cho phép, trường lồng trong mã trường, hoặc mã trường trong {@code mc:AlternateContent}.
         */
        ACTIVE_CONTENT,
        /** Quá 2.000 mục trong zip. */
        TOO_MANY_ENTRIES,
        /**
         * Quá 20 MB sau giải nén (đếm byte thật khi đọc), các phần được tìm chỗ điền cộng lại quá 5 MB, quá 100.000 phần
         * tử XML trong các phần đó, quá 2.000 chỗ điền (mọi lần xuất hiện, kể cả chỗ không điền được và sai dạng); hoặc,
         * lúc điền, chữ điền vào quá 2.000.000 đơn vị.
         */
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
        /**
         * {@code fill} trên mẫu có chỗ điền không điền được hoặc sai dạng; hoặc (khi nạp, cả lúc soát) dạng chỗ điền
         * nằm ở chỗ không bao giờ được điền: phần không được tìm chỗ điền (chi tiết {@code ENTRY}: tên phần), công thức,
         * mã trường hay chữ ngoài đoạn văn (chi tiết {@code ELEMENT}: {@code oMath}, {@code instrText}, {@code t}).
         */
        UNFILLABLE_PLACEHOLDER
    }

    /** Loại của {@link #detail()}. */
    public enum DetailKind {
        /** Không có chi tiết; {@code detail()} rỗng. */
        NONE,
        /** Tên mục zip (phần), ví dụ {@code word/vbaProject.bin}. */
        ENTRY,
        /** Đoạn cuối của loại quan hệ, ví dụ {@code attachedTemplate}, {@code image}, {@code hyperlink}, {@code package}. */
        RELATIONSHIP,
        /** Loại nội dung, ví dụ {@code application/vnd.ms-office.activeX+xml}. */
        CONTENT_TYPE,
        /** Tên trường viết hoa, ví dụ {@code MERGEFIELD}, {@code HYPERLINK}; rỗng khi trường không tên. */
        FIELD,
        /** Có trường lồng trong mã của trường khác; {@code detail()} là tên trường ngoài (có thể rỗng). */
        NESTED_FIELD,
        /** Tên cục bộ của phần tử XML bị cấm, ví dụ {@code mailMerge}, {@code AlternateContent}. */
        ELEMENT,
        /**
         * Giới hạn bị vượt: {@code 2000} (mục zip hay chỗ điền), {@code 20 MB}, {@code 5 MB}, {@code 100000} (phần tử),
         * {@code 2000000} (chữ điền vào).
         */
        LIMIT
    }

    private final Reason reason;
    private final DetailKind detailKind;
    private final String detail;

    public DocxTemplateException(Reason reason, String message) {
        this(reason, DetailKind.NONE, "", message, null);
    }

    public DocxTemplateException(Reason reason, String message, Throwable cause) {
        this(reason, DetailKind.NONE, "", message, cause);
    }

    public DocxTemplateException(Reason reason, DetailKind detailKind, String detail, String message) {
        this(reason, detailKind, detail, message, null);
    }

    public DocxTemplateException(Reason reason, DetailKind detailKind, String detail, String message, Throwable cause) {
        super("Mẫu DOCX không hợp lệ (" + reason.name() + "): " + message);
        this.reason = Objects.requireNonNull(reason);
        this.detailKind = Objects.requireNonNull(detailKind);
        this.detail = safeDetail(detail);
        if (cause != null) {
            initCause(cause);
        }
    }

    /** Độ dài tối đa (ký tự) của {@link #detail()}. */
    public static final int MAX_DETAIL_LENGTH = 64;

    /**
     * Chi tiết lấy từ tệp tải lên (tên mục, loại quan hệ, tên trường...) là chữ do người tải quyết: ký tự điều khiển
     * (C0, C1), ký tự định dạng ẩn (điều hướng hai chiều...), nửa cặp thay thế, ngắt dòng/đoạn Unicode thành {@code ?};
     * dài quá 64 ký tự thì giữ 63 ký tự đầu và thêm "…".
     */
    static String safeDetail(String detail) {
        if (detail == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(Math.min(detail.length(), MAX_DETAIL_LENGTH + 1));
        detail.codePoints().forEach(cp -> {
            int type = Character.getType(cp);
            boolean hidden = type == Character.CONTROL || type == Character.FORMAT || type == Character.SURROGATE
                    || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR;
            sb.appendCodePoint(hidden ? '?' : cp);
        });
        if (sb.length() <= MAX_DETAIL_LENGTH) {
            return sb.toString();
        }
        int cut = MAX_DETAIL_LENGTH - 1;
        if (Character.isHighSurrogate(sb.charAt(cut - 1))) {
            cut--;
        }
        return sb.substring(0, cut) + "…";
    }

    public Reason reason() {
        return reason;
    }

    public DetailKind detailKind() {
        return detailKind;
    }

    /** Chi tiết máy đọc được (không phải câu tiếng Việt); rỗng khi {@link #detailKind()} là {@code NONE}. */
    public String detail() {
        return detail;
    }
}
