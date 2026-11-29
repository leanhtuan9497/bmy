package vn.bmy.common.files;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;

/**
 * Giới hạn kiểu và kích thước tệp theo loại (Q-43). {@link S3FileStorage#presignUpload} tự áp nó trước khi ký, nên
 * không ký được đường nào vượt giới hạn; dịch vụ gọi {@link #check} sớm hơn nếu muốn trả 400 trước khi làm việc khác.
 */
public final class UploadPolicy {

    private static final long MIB = 1024L * 1024L;
    private static final long KIB = 1024L;

    /** Tên loại tệp hợp lệ, cũng là một đoạn của khóa tệp. */
    static final Pattern KIND = Pattern.compile("[a-z0-9][a-z0-9-]*");

    private final Map<String, Limit> kinds;

    /**
     * @throws IllegalStateException khi một loại có tên không hợp lệ, không có {@code content-types} hay không có
     *                               {@code max-size} (dương): cấu hình sai thì dịch vụ không khởi động
     */
    public UploadPolicy(Map<String, FilesProperties.KindLimit> kinds) {
        kinds.forEach(UploadPolicy::validate);
        this.kinds = kinds.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> new Limit(
                e.getValue().contentTypes().stream().map(UploadPolicy::normalize).collect(Collectors.toUnmodifiableSet()),
                e.getValue().maxSize().toBytes())));
    }

    private static void validate(String kind, FilesProperties.KindLimit limit) {
        if (!KIND.matcher(kind).matches()) {
            throw new IllegalStateException("Tên loại tệp trong bmy.files.kinds chỉ gồm chữ thường, số và dấu gạch ngang: "
                    + kind);
        }
        if (limit.contentTypes().stream().allMatch(t -> t == null || t.isBlank())) {
            throw new IllegalStateException("Thiếu cấu hình bmy.files.kinds." + kind + ".content-types");
        }
        if (limit.maxSize() == null || limit.maxSize().toBytes() <= 0) {
            throw new IllegalStateException("Thiếu cấu hình bmy.files.kinds." + kind + ".max-size (lớn hơn 0)");
        }
    }

    /** Ném DomainException 400 với code FILE_KIND_UNKNOWN, FILE_TYPE_NOT_ALLOWED, FILE_TOO_LARGE hoặc FILE_SIZE_INVALID. */
    public void check(String kind, String contentType, long sizeBytes) {
        Limit limit = kind == null ? null : kinds.get(kind);
        if (limit == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.FILE_KIND_UNKNOWN,
                    "Loại tệp không được hỗ trợ: " + kind);
        }
        if (contentType == null || !limit.contentTypes().contains(normalize(contentType))) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.FILE_TYPE_NOT_ALLOWED,
                    "Kiểu tệp không được nhận. Chỉ nhận: " + String.join(", ", limit.contentTypes().stream().sorted().toList()));
        }
        if (sizeBytes <= 0) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.FILE_SIZE_INVALID,
                    "Kích thước tệp không hợp lệ: phải lớn hơn 0");
        }
        if (sizeBytes > limit.maxBytes()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.FILE_TOO_LARGE,
                    "Tệp quá lớn: tối đa " + format(limit.maxBytes()));
        }
    }

    /** Dạng chuẩn của kiểu nội dung: bỏ khoảng trắng hai đầu, chữ thường. Đây cũng là giá trị được ký. */
    static String normalize(String contentType) {
        return contentType.trim().toLowerCase(Locale.ROOT);
    }

    /** 10485760 → "10 MB"; số không chẵn MB thì theo KB, rồi theo byte. */
    static String format(long bytes) {
        if (bytes >= MIB && bytes % MIB == 0) {
            return bytes / MIB + " MB";
        }
        if (bytes >= KIB && bytes % KIB == 0) {
            return bytes / KIB + " KB";
        }
        return bytes + " byte";
    }

    private record Limit(Set<String> contentTypes, long maxBytes) {
    }
}
