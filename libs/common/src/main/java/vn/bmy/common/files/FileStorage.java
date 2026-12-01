package vn.bmy.common.files;

import java.net.URI;
import java.util.Optional;

/**
 * Kho tệp của một dịch vụ (Q-42). Mã nghiệp vụ chỉ thấy interface này, không thấy S3.
 *
 * <p>Tệp không đi qua dịch vụ: giao diện xin đường tải lên đã ký, tải thẳng lên kho, rồi báo xong; dịch vụ
 * {@link #stat(String) đọc thông tin tệp} trên kho để khớp với điều đã khai trước khi gắn vào đối tượng (Q-43).
 *
 * <p>Mọi khóa thuộc tiền tố của dịch vụ ({@code bmy.files.prefix}); khóa ngoài tiền tố bị từ chối
 * ({@link IllegalArgumentException}).
 */
public interface FileStorage {

    /** Khóa mới "<prefix>/<kind>/<uuid>"; không chứa tên người hay số giấy tờ. */
    String newKey(String kind);

    /** Ký đường PUT có kèm Content-Type và Content-Length, hạn bmy.files.upload-ttl. */
    PresignedUpload presignUpload(String key, String contentType, long sizeBytes);

    /** Ký đường GET, hạn bmy.files.download-ttl. */
    URI presignDownload(String key);

    /** Kích thước và kiểu của tệp trên kho; rỗng khi không có. */
    Optional<StoredFile> stat(String key);

    /** Xóa; không có tệp cũng không lỗi. */
    void delete(String key);

    /**
     * Nội dung tệp, để dịch vụ tự đọc một tệp nhỏ (ví dụ mẫu hợp đồng của Cho thuê); rỗng khi không có. Tệp lớn hơn
     * {@code maxBytes} thì {@link IllegalStateException} mà không đọc hết (giới hạn bộ nhớ do bên gọi đặt).
     */
    Optional<byte[]> read(String key, long maxBytes);
}
