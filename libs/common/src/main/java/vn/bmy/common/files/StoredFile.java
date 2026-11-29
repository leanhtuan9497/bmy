package vn.bmy.common.files;

/**
 * Thông tin một tệp đang có trên kho.
 *
 * @param key         khóa tệp
 * @param sizeBytes   kích thước thật (byte)
 * @param contentType kiểu nội dung kho đã lưu (đúng giá trị đã ký khi tải lên)
 */
public record StoredFile(String key, long sizeBytes, String contentType) {
}
