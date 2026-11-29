package vn.bmy.common.files;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

/**
 * Đường tải lên đã ký, trả cho giao diện.
 *
 * @param key       khóa tệp trên kho
 * @param url       đường {@code PUT} đã ký (theo {@code bmy.files.public-endpoint})
 * @param headers   các tiêu đề đã ký (tên viết thường, trừ {@code host}) mà yêu cầu {@code PUT} phải mang đúng giá
 *                  trị: {@code content-type}, {@code content-length} và {@code if-none-match: *} (ghi một lần: kho
 *                  trả 412 nếu khóa đã có tệp); {@code content-length} do trình duyệt tự đặt theo thân tệp
 * @param expiresAt lúc đường hết hạn
 */
public record PresignedUpload(String key, URI url, Map<String, String> headers, Instant expiresAt) {

    public PresignedUpload {
        headers = Map.copyOf(headers);
    }
}
