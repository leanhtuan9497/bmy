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
            throw rejected(status, e);
        }
        if (!inspection.malformed().isEmpty()) {
            Echo texts = echo(inspection.malformed());
            throw new TemplateInvalidException(status, MALFORMED_PLACEHOLDER, texts.items(), "Các chỗ sau trông như "
                    + "chỗ điền nhưng sai dạng: " + String.join(", ", texts.items()) + texts.more() + ". Chỗ điền phải "
                    + "viết liền dạng {{ten_truong}}: chữ thường không dấu, số, dấu gạch dưới, không có khoảng trắng "
                    + "hay chữ hoa. Sửa lại trong Word, lưu rồi tải lên lại.");
        }
        if (!inspection.unfillable().isEmpty()) {
            Echo names = echo(inspection.unfillable());
            throw new TemplateInvalidException(status, DocxTemplateException.Reason.UNFILLABLE_PLACEHOLDER.name(),
                    names.items(), "Các chỗ điền sau không điền được: " + braces(names.items()) + names.more()
                            + ". Trong Word, xóa rồi gõ lại từng chỗ điền liền một mạch, không có tab, xuống dòng hay "
                            + "trường (field) ở giữa; nếu tệp đang theo dõi thay đổi (Track Changes) thì chấp nhận hết "
                            + "các thay đổi (Accept All Changes) trước. Lưu rồi tải lên lại.");
        }
        Set<String> unknown = new TreeSet<>(inspection.placeholders());
        unknown.removeAll(ContractTemplateFields.names());
        if (!unknown.isEmpty()) {
            Echo names = echo(unknown);
            throw new TemplateInvalidException(status, UNKNOWN_FIELD, names.items(), "Mẫu có trường hệ thống không "
                    + "biết: " + braces(names.items()) + names.more() + ". Xem danh sách trường ở màn Cài đặt, sửa tên "
                    + "trường cho đúng rồi tải lên lại.");
        }
        return new TreeSet<>(inspection.placeholders());
    }

    /** Số mục tối đa chép lại từ tệp vào {@code fields} và lời nhắn. */
    static final int MAX_ECHOED_ITEMS = 10;
    /** Độ dài tối đa (ký tự) của mỗi mục chép lại từ tệp. */
    static final int MAX_ECHOED_LENGTH = 80;

    /** Những mục chép lại từ tệp: tối đa 10 mục đã làm sạch, và phần đuôi "(và N mục khác)" khi còn. */
    private record Echo(List<String> items, String more) {
    }

    private static Echo echo(java.util.Collection<String> values) {
        List<String> sorted = List.copyOf(new TreeSet<>(values));
        List<String> items = sorted.stream().limit(MAX_ECHOED_ITEMS).map(ContractTemplateCheck::clean).toList();
        int rest = sorted.size() - items.size();
        return new Echo(items, rest > 0 ? " (và " + rest + " mục khác)" : "");
    }

    /**
     * Chữ lấy từ tệp tải lên, trước khi chép vào lời nhắn hay {@code fields}: bỏ ký tự điều khiển (C0, C1, kể cả tab,
     * xuống dòng), ký tự định dạng vô hình (điều hướng hai chiều U+202A–U+202E, U+2066–U+2069, U+200E, U+200F...),
     * nửa cặp thay thế lẻ, dấu ngắt dòng, ngắt đoạn Unicode; dài quá 80 ký tự thì giữ 79 ký tự đầu và thêm "…".
     */
    static String clean(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        s.codePoints().forEach(cp -> {
            int type = Character.getType(cp);
            if (type != Character.CONTROL && type != Character.FORMAT && type != Character.SURROGATE
                    && type != Character.LINE_SEPARATOR && type != Character.PARAGRAPH_SEPARATOR) {
                sb.appendCodePoint(cp);
            }
        });
        if (sb.length() > MAX_ECHOED_LENGTH) {
            int cut = MAX_ECHOED_LENGTH - 1;
            if (Character.isHighSurrogate(sb.charAt(cut - 1))) {
                cut--;
            }
            return sb.substring(0, cut) + "…";
        }
        return sb.toString();
    }

    private static String braces(List<String> names) {
        return names.stream().map(n -> "{{" + n + "}}").collect(Collectors.joining(", "));
    }

    /** Từ chối theo mã lý do và chi tiết của bộ đọc, với câu hướng dẫn tương ứng. */
    static TemplateInvalidException rejected(HttpStatus status, DocxTemplateException e) {
        return new TemplateInvalidException(status, e.reason().name(), List.of(), message(e.reason(), e.detailKind(), e.detail()));
    }

    /**
     * Câu hướng dẫn theo mã lý do và chi tiết ({@link DocxTemplateException#detailKind()}, {@link DocxTemplateException#detail()}):
     * quan hệ ra ngoài và nội dung chủ động có câu riêng theo loại quan hệ, tên trường hay phần tử; còn lại theo mã lý do.
     */
    static String message(DocxTemplateException.Reason reason, DocxTemplateException.DetailKind kind, String rawDetail) {
        // Chi tiết lấy từ tệp (tên trường, loại quan hệ...): làm sạch và cắt ngắn trước khi chép vào lời nhắn.
        String detail = clean(rawDetail);
        if (reason == DocxTemplateException.Reason.EXTERNAL_RELATIONSHIP) {
            String hyperlink = "Tệp có liên kết (hyperlink) tới đích không phải trang web hay địa chỉ liên lạc (ví dụ đường "
                    + "dẫn tới một tệp trên máy hay trong mạng nội bộ). Mẫu chỉ được có liên kết bắt đầu bằng http, https, "
                    + "mailto hoặc tel. Trong Word bấm chuột phải vào liên kết → Edit Hyperlink để sửa, hoặc Remove "
                    + "Hyperlink; lưu rồi tải lên lại.";
            if (kind == DocxTemplateException.DetailKind.FIELD) {
                return hyperlink;
            }
            if (kind == DocxTemplateException.DetailKind.RELATIONSHIP) {
                switch (detail) {
                    case "attachedTemplate" -> {
                        return "Tệp đang gắn với một mẫu Word bên ngoài (attached template). Trong Word: Developer → "
                                + "Document Template, xóa đường dẫn mẫu đính kèm (để Normal) và bấm OK; chưa thấy thẻ "
                                + "Developer thì bật ở File → Options → Customize Ribbon, đánh dấu Developer. Lưu rồi tải "
                                + "lên lại.";
                    }
                    case "image" -> {
                        return "Tệp có ảnh chèn kiểu liên kết tới tệp nằm ngoài (Link to File). Xóa ảnh đó rồi chèn ảnh "
                                + "thật vào tệp (Insert → Pictures → This Device, chọn Insert; chèn ảnh thật, không dùng "
                                + "Link to File). Lưu rồi tải lên lại.";
                    }
                    case "hyperlink" -> {
                        return hyperlink;
                    }
                    default -> {
                        return "Tệp liên kết tới nội dung nằm ngoài tệp (" + detail + "), ví dụ khung, tài liệu con hay "
                                + "đối tượng liên kết. Nhúng nội dung đó vào tệp hoặc xóa liên kết (File → Info → Edit "
                                + "Links to Files → Break Link), lưu rồi tải lên lại.";
                    }
                }
            }
        }
        if (reason == DocxTemplateException.Reason.ACTIVE_CONTENT) {
            String altF9 = " Trong Word bấm Alt+F9 để hiện mã trường (field code), xóa trường đó hoặc chọn nó rồi bấm "
                    + "Ctrl+Shift+F9 để đổi thành chữ thường, bấm Alt+F9 lần nữa, lưu rồi tải lên lại.";
            switch (kind) {
                case FIELD -> {
                    if (detail.isEmpty()) {
                        return "Mẫu có trường (field) không tên, thường do mã trường bị xóa dở khi đang theo dõi thay "
                                + "đổi. Trong Word chấp nhận hết các thay đổi (Review → Accept All Changes) rồi lưu lại; "
                                + "nếu vẫn bị từ chối thì tìm trường đó." + altF9;
                    }
                    return "Mẫu có trường (field) " + detail + " không được phép trong mẫu hợp đồng (chỉ cho các trường "
                            + "như PAGE, NUMPAGES, DATE, REF, TOC, HYPERLINK...)." + altF9;
                }
                case NESTED_FIELD -> {
                    return "Mẫu có trường (field) lồng trong mã của một trường khác" + (detail.isEmpty() ? "" : " (" + detail
                            + ")") + "; mẫu hợp đồng không cho trường lồng." + altF9;
                }
                case ELEMENT -> {
                    if (detail.equals("mailMerge")) {
                        return "Tệp đang là tài liệu trộn thư (Mail Merge). Trong Word chọn Mailings → Start Mail Merge → "
                                + "Normal Word Document, lưu rồi tải lên lại.";
                    }
                    return "Mẫu có trường (field) nằm trong hộp chữ hay hình vẽ; mẫu hợp đồng không cho trường ở đó. Đưa "
                            + "trường ra ngoài hộp chữ hoặc đổi thành chữ thường." + altF9;
                }
                case RELATIONSHIP -> {
                    if (detail.equalsIgnoreCase("package")) {
                        return "Mẫu có biểu đồ Word (chart) hoặc tệp nhúng (Excel, tài liệu khác); mẫu hợp đồng chưa hỗ trợ "
                                + "biểu đồ và đối tượng nhúng. Xóa chúng, hoặc chép rồi dán lại dưới dạng ảnh (Paste "
                                + "Special → Picture), lưu rồi tải lên lại.";
                    }
                    return message(reason);
                }
                default -> {
                    return message(reason);
                }
            }
        }
        if (reason == DocxTemplateException.Reason.TOO_LARGE && kind == DocxTemplateException.DetailKind.LIMIT) {
            if (detail.equals(String.valueOf(DocxTemplate.MAX_PLACEHOLDERS))) {
                return "Mẫu có quá 2.000 chỗ điền (tính mọi lần xuất hiện, kể cả chỗ viết sai dạng). Một hợp đồng chỉ "
                        + "cần mỗi trường vài lần; xóa các chỗ điền lặp lại thừa (thường do dán lặp một đoạn), lưu rồi "
                        + "tải lên lại.";
            }
            if (detail.equals(String.valueOf(DocxTemplate.MAX_FILLED_CHARS))) {
                return "Tệp hợp đồng sinh từ mẫu này quá lớn: chữ điền vào các chỗ điền cộng lại quá 2.000.000 ký tự "
                        + "(mỗi xuống dòng tính 32), thường do một chỗ điền nhiều dòng như {{cac_khoan_phi}} hay "
                        + "{{nguoi_o_cung}} lặp lại rất nhiều lần. Bớt các chỗ điền lặp lại trong mẫu, lưu rồi tải lên lại.";
            }
        }
        if (reason == DocxTemplateException.Reason.UNFILLABLE_PLACEHOLDER
                && (kind == DocxTemplateException.DetailKind.ENTRY || kind == DocxTemplateException.DetailKind.ELEMENT)) {
            return "Mẫu có chỗ điền nằm trong " + unfilledPlace(kind, detail) + ", nơi hệ thống không điền; "
                    + "chỗ điền chỉ đặt được trong thân văn bản, đầu trang, chân trang, ô bảng, hộp chữ. Chuyển chỗ điền "
                    + "đó ra thân văn bản (hoặc xóa nó), lưu rồi tải lên lại.";
        }
        if ((reason == DocxTemplateException.Reason.DOCTYPE || reason == DocxTemplateException.Reason.INVALID_XML)
                && kind == DocxTemplateException.DetailKind.ENTRY
                && detail.toLowerCase(java.util.Locale.ROOT).endsWith(".svg")) {
            return "Tệp có ảnh dạng SVG mà hệ thống không đọc được. Xóa ảnh đó rồi chèn ảnh dạng PNG hoặc JPG thay cho "
                    + "SVG, lưu rồi tải lên lại.";
        }
        return message(reason);
    }

    /**
     * Chỗ trong tệp mà chỗ điền không bao giờ được điền, theo chi tiết của bộ đọc: tên phần (chú thích, nhận xét, khối
     * dựng sẵn, phần khác) hay loại phần tử (công thức, mã trường, chữ ngoài đoạn văn).
     */
    private static String unfilledPlace(DocxTemplateException.DetailKind kind, String detail) {
        if (kind == DocxTemplateException.DetailKind.ELEMENT) {
            return switch (detail) {
                case "oMath" -> "công thức (equation)";
                case "instrText" -> "mã trường (field, ví dụ QUOTE; bấm Alt+F9 để thấy mã trường)";
                case "t" -> "chữ nằm ngoài đoạn văn";
                default -> "phần tử " + detail;
            };
        }
        String part = detail.toLowerCase(java.util.Locale.ROOT);
        if (part.endsWith("footnotes.xml")) {
            return "chú thích cuối trang (footnote)";
        }
        if (part.endsWith("endnotes.xml")) {
            return "chú thích cuối tài liệu (endnote)";
        }
        if (part.contains("comments")) {
            return "nhận xét (comment)";
        }
        if (part.contains("glossary/")) {
            return "khối dựng sẵn (Quick Parts, AutoText)";
        }
        return "phần " + detail + " của tệp (không phải thân văn bản)";
    }

    /** Câu hướng dẫn chung cho từng mã lý do của {@link DocxTemplateException}. */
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
            case ACTIVE_CONTENT -> "Tệp có nội dung nhúng hoặc tự chạy (đối tượng OLE, điều khiển ActiveX, tài liệu "
                    + "nhúng). Xóa các đối tượng đó khỏi mẫu, lưu rồi tải lên lại.";
            case TOO_MANY_ENTRIES, TOO_LARGE -> "Tệp quá lớn: quá 2.000 thành phần hay quá 20 MB sau khi giải nén, "
                    + "hoặc phần thân, đầu trang, chân trang cộng lại quá 5 MB, quá 100.000 phần tử (đoạn, đoạn chữ, "
                    + "ô bảng...) hay quá 2.000 chỗ điền. Bớt các đoạn trống thừa, định dạng lặt vặt và chỗ điền lặp lại, "
                    + "bớt hoặc nén ảnh (File → Compress Pictures), lưu rồi tải lên lại.";
            case UNSAFE_ENTRY_NAME, DUPLICATE_ENTRY, DOCTYPE, INVALID_XML, UNSUPPORTED_ENCODING ->
                    "Cấu trúc bên trong tệp không hợp lệ (tệp không do Word lưu, hoặc đã bị sửa bằng công cụ khác). "
                    + SAVE_AS_DOCX;
            case UNFILLABLE_PLACEHOLDER -> "Mẫu có chỗ điền không điền được hoặc sai dạng. Trong Word, gõ lại từng chỗ "
                    + "điền liền một mạch dạng {{ten_truong}}, không có tab, xuống dòng hay trường ở giữa; chấp nhận "
                    + "hết các thay đổi đang theo dõi. Lưu rồi tải lên lại.";
        };
    }
}
