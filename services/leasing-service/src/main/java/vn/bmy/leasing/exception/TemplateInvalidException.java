package vn.bmy.leasing.exception;

import java.util.List;

import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;

/**
 * Mẫu hợp đồng không dùng được (kế hoạch 2e, việc 6): {@code TEMPLATE_INVALID}, 422 khi tải lên, 409 khi sinh tệp từ
 * mẫu đã lưu. {@code reason} là mã lý do ổn định (mã của {@link DocxTemplateException.Reason}, hoặc
 * {@code UNKNOWN_FIELD}, {@code MALFORMED_PLACEHOLDER}, {@code FILL_FAILED}); {@code fields} là tên các chỗ điền liên
 * quan (rỗng khi không áp dụng). {@link TemplateInvalidHandler} ghi cả hai vào problem+json.
 */
public class TemplateInvalidException extends DomainException {

    public static final String CODE = "TEMPLATE_INVALID";

    private final String reason;
    private final transient List<String> fields;

    public TemplateInvalidException(HttpStatus status, String reason, List<String> fields, String message) {
        super(status, CODE, message);
        this.reason = reason;
        this.fields = List.copyOf(fields);
    }

    public String getReason() {
        return reason;
    }

    public List<String> getFields() {
        return fields;
    }
}
