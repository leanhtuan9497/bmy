package vn.bmy.leasing.service;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import vn.bmy.leasing.exception.DocxTemplateException;
import vn.bmy.leasing.exception.TemplateInvalidException;

/**
 * Kiểm một tệp mẫu hợp đồng (kế hoạch 2e, việc 6): đọc bằng {@link DocxTemplate#inspect}, từ chối tệp hỏng, nguy hiểm,
 * có chỗ điền không điền được hay sai dạng, hoặc có trường hệ thống không biết ({@link ContractTemplateFields}). Lời
 * nhắn là câu tiếng Việt nói người vận hành phải làm gì; không chép thông báo của bộ đọc. Java thuần.
 */
public final class ContractTemplateCheck {

    public static final String UNKNOWN_FIELD = "UNKNOWN_FIELD";
    public static final String MALFORMED_PLACEHOLDER = "MALFORMED_PLACEHOLDER";
    public static final String FILL_FAILED = "FILL_FAILED";

    private static final String SAVE_AS_DOCX = "Mở tệp bằng Word, chọn Lưu thành (Save As) kiểu \"Word Document "
            + "(*.docx)\" rồi tải lên lại.";

    private ContractTemplateCheck() {
    }

    /**
     * Kiểm mẫu; hợp lệ thì trả tên các chỗ điền (xếp theo tên). Không hợp lệ: {@link TemplateInvalidException} với
     * {@code status} (422 khi tải lên, 409 khi sinh từ mẫu đã lưu). Thứ tự: lỗi tệp, chỗ điền sai dạng, chỗ điền không
     * điền được, trường lạ.
     */
    public static Set<String> check(byte[] docx, HttpStatus status) {
        DocxTemplate.Inspection inspection;
        try {
            inspection = DocxTemplate.inspect(docx);
        } catch (DocxTemplateException e) {
            throw rejected(status, e.reason());
        }
        if (!inspection.malformed().isEmpty()) {
            List<String> texts = List.copyOf(new TreeSet<>(inspection.malformed()));
            throw new TemplateInvalidException(status, MALFORMED_PLACEHOLDER, texts, "Các chỗ sau trông như chỗ điền "
                    + "nhưng sai dạng: " + String.join(", ", texts) + ". Chỗ điền phải viết liền dạng {{ten_truong}}: "
                    + "chữ thường không dấu, số, dấu gạch dưới, không có khoảng trắng hay chữ hoa. Sửa lại trong Word, "
                    + "lưu rồi tải lên lại.");
        }
        if (!inspection.unfillable().isEmpty()) {
            List<String> names = List.copyOf(new TreeSet<>(inspection.unfillable()));
            throw new TemplateInvalidException(status, DocxTemplateException.Reason.UNFILLABLE_PLACEHOLDER.name(),
                    names, "Các chỗ điền sau không điền được: " + braces(names) + ". Trong Word, xóa rồi gõ lại "
                            + "từng chỗ điền liền một mạch, không có tab, xuống dòng hay trường (field) ở giữa; nếu tệp "
                            + "đang theo dõi thay đổi (Track Changes) thì chấp nhận hết các thay đổi (Accept All "
                            + "Changes) trước. Lưu rồi tải lên lại.");
        }
        Set<String> unknown = new TreeSet<>(inspection.placeholders());
        unknown.removeAll(ContractTemplateFields.names());
        if (!unknown.isEmpty()) {
            List<String> names = List.copyOf(unknown);
            throw new TemplateInvalidException(status, UNKNOWN_FIELD, names, "Mẫu có trường hệ thống không biết: "
                    + braces(names) + ". Xem danh sách trường ở màn Cài đặt (GET /v1/contract-template/fields), sửa "
                    + "tên trường cho đúng rồi tải lên lại.");
        }
        return new TreeSet<>(inspection.placeholders());
    }

    private static String braces(List<String> names) {
        return names.stream().map(n -> "{{" + n + "}}").collect(Collectors.joining(", "));
    }

    /** Từ chối theo mã lý do của bộ đọc, với câu hướng dẫn tương ứng. */
    static TemplateInvalidException rejected(HttpStatus status, DocxTemplateException.Reason reason) {
        return new TemplateInvalidException(status, reason.name(), List.of(), message(reason));
    }

    /** Câu hướng dẫn cho từng mã lý do của {@link DocxTemplateException}. */
    static String message(DocxTemplateException.Reason reason) {
        return switch (reason) {
            case NOT_ZIP -> "Tệp không đọc được như tệp Word: tệp hỏng, tải lên dở, hoặc không phải tệp .docx. "
                    + SAVE_AS_DOCX;
            case MISSING_DOCUMENT, NOT_DOCUMENT -> "Tệp không phải tài liệu Word thường (có thể là tệp mẫu .dotx hay "
                    + "tệp khác đổi đuôi thành .docx). Trong Word chọn Lưu thành kiểu \"Word Document (*.docx)\", không "
                    + "chọn \"Word Template\", rồi tải lên lại.";
            case MACRO_ENABLED -> "Tệp có macro. Lưu lại thành kiểu \"Word Document (*.docx)\" (không phải .docm, "
                    + "không giữ macro) rồi tải lên lại.";
            case EXTERNAL_RELATIONSHIP -> "Tệp đang gắn với một mẫu Word bên ngoài hoặc liên kết tới nội dung nằm "
                    + "ngoài tệp (ảnh liên kết, khung, tài liệu con). Trong Word: Developer → Document Template, xóa "
                    + "đường dẫn mẫu đính kèm (để Normal) và bấm OK; ảnh hay đối tượng liên kết thì nhúng vào tệp "
                    + "(File → Info → Edit Links to Files → Break Link, hoặc chèn lại ảnh). Lưu rồi tải lên lại.";
            case ACTIVE_CONTENT -> "Tệp có nội dung nhúng hoặc tự chạy (đối tượng OLE, điều khiển ActiveX, trường DDE, "
                    + "INCLUDETEXT, INCLUDEPICTURE, IMPORT hay tài liệu nhúng). Xóa các đối tượng, trường đó khỏi mẫu, "
                    + "lưu rồi tải lên lại.";
            case TOO_MANY_ENTRIES, TOO_LARGE -> "Tệp quá lớn sau khi giải nén (quá nhiều thành phần, quá 20 MB, hoặc "
                    + "phần thân, đầu trang, chân trang quá 5 MB). Bớt hoặc nén ảnh (File → Compress Pictures), lưu "
                    + "rồi tải lên lại.";
            case UNSAFE_ENTRY_NAME, DUPLICATE_ENTRY, DOCTYPE, INVALID_XML, UNSUPPORTED_ENCODING ->
                    "Cấu trúc bên trong tệp không hợp lệ (tệp không do Word lưu, hoặc đã bị sửa bằng công cụ khác). "
                    + SAVE_AS_DOCX;
            case UNFILLABLE_PLACEHOLDER -> "Mẫu có chỗ điền không điền được hoặc sai dạng. Trong Word, gõ lại từng chỗ "
                    + "điền liền một mạch dạng {{ten_truong}}, không có tab, xuống dòng hay trường ở giữa; chấp nhận "
                    + "hết các thay đổi đang theo dõi. Lưu rồi tải lên lại.";
        };
    }
}
