package vn.bmy.leasing.service;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import vn.bmy.common.error.DomainException;

/**
 * Giới hạn số lượt điền mẫu hợp đồng chạy cùng lúc (kế hoạch 2e, việc 6): một lượt giữ tệp mẫu, các phần XML đã dựng
 * cây và tệp ra trong bộ nhớ, có thể tới vài chục MB, mà dịch vụ chỉ có 512 MB. Lượt không lấy được chỗ trong
 * {@code bmy.leasing.contract-document.permit-wait} (mặc định 5 giây) nhận 503 {@code DOCUMENT_BUSY}. Số chỗ:
 * {@code bmy.leasing.contract-document.max-concurrent} (mặc định 2).
 */
@Component
public class FillPermits {

    private static final Logger log = LoggerFactory.getLogger(FillPermits.class);

    private final Semaphore semaphore;
    private final Duration wait;

    @Autowired
    public FillPermits(@Value("${bmy.leasing.contract-document.max-concurrent:2}") int maxConcurrent,
            @Value("${bmy.leasing.contract-document.permit-wait:5s}") Duration wait) {
        if (maxConcurrent < 1) {
            throw new IllegalStateException(
                    "bmy.leasing.contract-document.max-concurrent phải từ 1 trở lên: " + maxConcurrent);
        }
        if (wait == null || wait.isNegative()) {
            throw new IllegalStateException("bmy.leasing.contract-document.permit-wait không được âm: " + wait);
        }
        this.semaphore = new Semaphore(maxConcurrent, true);
        this.wait = wait;
    }

    /** Số lượt đang chờ chỗ (ước lượng, để theo dõi và kiểm thử). */
    public int queueLength() {
        return semaphore.getQueueLength();
    }

    /** Mã lỗi khi lượt điền gặp lỗi nghiêm trọng (hết bộ nhớ...): 503. */
    public static final String RESOURCES_EXHAUSTED = "DOCUMENT_RESOURCES_EXHAUSTED";

    /** Như {@link #call(String, Supplier)}, mô tả chung (không có mã). */
    public <T> T call(Supplier<T> work) {
        return call("điền mẫu hợp đồng", work);
    }

    /**
     * Chạy {@code work} khi có chỗ; hết thời gian chờ (hay bị ngắt khi chờ): 503 {@code DOCUMENT_BUSY}. Chỗ luôn được
     * trả. Một {@link Error} (hết bộ nhớ, tràn ngăn xếp...) ném ra <b>trong</b> {@code work} được ghi {@code ERROR} chỉ
     * với {@code what} (mô tả có mã, không dữ liệu cá nhân) và tên lớp của lỗi (không chép thông báo của lỗi), rồi thành
     * 503 {@value #RESOURCES_EXHAUSTED}; dữ liệu của lượt đó đã thành rác khi lỗi thoát ra. {@link Error} ở chỗ khác của
     * dịch vụ không bị bắt ở đây.
     */
    public <T> T call(String what, Supplier<T> work) {
        boolean acquired;
        try {
            acquired = semaphore.tryAcquire(wait.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            acquired = false;
        }
        if (!acquired) {
            throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, "DOCUMENT_BUSY",
                    "Đang có nhiều yêu cầu sinh hợp đồng cùng lúc. Vui lòng thử lại sau ít giây.");
        }
        try {
            return work.get();
        } catch (Error e) {
            log.error("Lỗi nghiêm trọng {} khi {}; đã trả chỗ, trả 503 {}", e.getClass().getName(), what,
                    RESOURCES_EXHAUSTED);
            throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, RESOURCES_EXHAUSTED,
                    "Máy chủ không đủ tài nguyên để xử lý mẫu hợp đồng lúc này. Vui lòng thử lại sau ít phút; nếu "
                            + "vẫn lỗi, báo quản trị.");
        } finally {
            semaphore.release();
        }
    }
}
