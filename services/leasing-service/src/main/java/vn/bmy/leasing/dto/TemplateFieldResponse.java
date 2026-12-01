package vn.bmy.leasing.dto;

/** Một trường điền sẵn của mẫu hợp đồng: tên dùng trong mẫu ({@code {{name}}}), mô tả, ví dụ. */
public record TemplateFieldResponse(String name, String description, String example) {
}
