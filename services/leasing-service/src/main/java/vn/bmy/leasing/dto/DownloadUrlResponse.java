package vn.bmy.leasing.dto;

import java.net.URI;
import java.time.Instant;

/** Đường tải xuống có hạn. Ai cầm đường trong hạn cũng tải được: không ghi vào log. */
public record DownloadUrlResponse(URI url, Instant expiresAt) {
}
