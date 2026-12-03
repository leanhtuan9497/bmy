package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;

/** Giới hạn số lượt điền mẫu chạy cùng lúc (kế hoạch 2e, việc 6): Java thuần. */
@ExtendWith(OutputCaptureExtension.class)
class FillPermitsTest {

    @Test void requestThatCannotGetAPermitInTimeIs503AndPermitIsReleased() throws Exception {
        FillPermits permits = new FillPermits(1, Duration.ofMillis(200));
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<String> first = pool.submit(() -> permits.call(() -> {
                holding.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "một";
            }));
            assertThat(holding.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(permits.queueLength()).isZero();
            long started = System.nanoTime();
            assertThatThrownBy(() -> permits.call(() -> "hai"))
                    .isInstanceOfSatisfying(DomainException.class, e -> {
                        assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                        assertThat(e.getCode()).isEqualTo("DOCUMENT_BUSY");
                    });
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isGreaterThanOrEqualTo(Duration.ofMillis(150));
            release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo("một");
            assertThat(permits.call(() -> "ba")).isEqualTo("ba");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void permitIsReleasedWhenWorkThrows() {
        FillPermits permits = new FillPermits(1, Duration.ofMillis(50));
        assertThatThrownBy(() -> permits.call(() -> {
            throw new IllegalStateException("hỏng");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(permits.call(() -> "được")).isEqualTo("được");
    }

    /**
     * Đợt sửa cuối kế hoạch 2e: lỗi nghiêm trọng (hết bộ nhớ, hay {@link Error} khác) trong lượt điền trả chỗ, ghi
     * {@code ERROR} chỉ với mô tả có mã (không chép thông báo của lỗi), và thành 503 {@code DOCUMENT_RESOURCES_EXHAUSTED}.
     */
    @Test void errorInsideWorkReleasesPermitAndBecomes503(CapturedOutput output) {
        FillPermits permits = new FillPermits(1, Duration.ofMillis(50));
        for (Error error : java.util.List.of(new OutOfMemoryError("Java heap space Phạm Quốc Bảo"),
                new StackOverflowError("Phạm Quốc Bảo"))) {
            assertThatThrownBy(() -> permits.call("sinh hợp đồng 1234", () -> {
                throw error;
            })).isInstanceOfSatisfying(DomainException.class, e -> {
                assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                assertThat(e.getCode()).isEqualTo(FillPermits.RESOURCES_EXHAUSTED);
            });
            assertThat(permits.call(() -> "còn chỗ")).isEqualTo("còn chỗ");
        }
        assertThat(output.getAll()).contains("ERROR").contains("sinh hợp đồng 1234").contains("OutOfMemoryError")
                .contains("StackOverflowError").doesNotContain("Phạm Quốc Bảo");
    }

    @Test void invalidSettingsAreRejected() {
        assertThatThrownBy(() -> new FillPermits(0, Duration.ofSeconds(1))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new FillPermits(2, Duration.ofSeconds(-1))).isInstanceOf(IllegalStateException.class);
    }
}
