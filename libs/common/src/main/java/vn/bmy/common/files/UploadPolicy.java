package vn.bmy.common.files;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;

/**
 * Giới hạn kiểu và kích thước tệp theo loại (Q-43), kiểm trước khi ký đường tải lên. Kho cũng tự chặn tệp khác
 * kích thước hay kiểu đã ký, nhưng chỉ dịch vụ biết giới hạn của từng loại.
 */
public final class UploadPolicy {

    private static final long MIB = 1024L * 1024L;
    private static final long KIB = 1024L;

    private final Map<String, Limit> kinds;

    public UploadPolicy(Map<String, FilesProperties.KindLimit> kinds) {
        this.kinds = kinds.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> new Limit(
                e.getValue().contentTypes().stream().map(UploadPolicy::normalize).collect(Collectors.toUnmodifiableSet()),
                e.getValue().maxSize() == null ? 0 : e.getValue().maxSize().toBytes())));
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

    private static String normalize(String contentType) {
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
