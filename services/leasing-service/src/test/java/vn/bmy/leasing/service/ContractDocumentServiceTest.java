package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.files.FileStorage;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.FileStatus;
import vn.bmy.leasing.entity.StoredFile;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.OwnerCopyRepository;
import vn.bmy.leasing.repository.PropertyCopyRepository;
import vn.bmy.leasing.repository.StoredFileRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * {@link ContractDocumentService} với kho tệp giả (đợt sửa cuối kế hoạch 2e): kho lỗi khi đọc mẫu là 503
 * {@code STORAGE_UNAVAILABLE}, lỗi nghiêm trọng trong lượt đọc mẫu là 503 {@code DOCUMENT_RESOURCES_EXHAUSTED} và trả
 * chỗ; ngày lấy đơn giá phí. Không cần cơ sở dữ liệu: kho dữ liệu là đồ giả của Mockito.
 */
@ExtendWith(OutputCaptureExtension.class)
class ContractDocumentServiceTest {

    UUID propertyId = UUID.randomUUID();
    FileStorage storage = mock(FileStorage.class);
    FillPermits permits = new FillPermits(1, Duration.ofMillis(50));
    ContractDocumentService service;

    @BeforeEach void setUp() {
        PropertyCopyRepository properties = mock(PropertyCopyRepository.class);
        when(properties.exists(propertyId)).thenReturn(true);
        StoredFileRepository files = mock(StoredFileRepository.class);
        StoredFile template = new StoredFile("leasing/contract-template/" + UUID.randomUUID(),
                FileService.KIND_CONTRACT_TEMPLATE, FileOwnerType.PROPERTY, propertyId, "Mẫu Phạm Quốc Bảo.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", 1_000);
        when(files.findFirstByOwnerTypeAndOwnerIdAndKindAndStatus(eq(FileOwnerType.PROPERTY), eq(propertyId),
                eq(FileService.KIND_CONTRACT_TEMPLATE), eq(FileStatus.ATTACHED))).thenReturn(Optional.of(template));
        service = new ContractDocumentService(mock(ContractRepository.class), mock(TenantRepository.class),
                mock(UnitCopyRepository.class), properties, mock(OwnerCopyRepository.class), files,
                mock(PeriodInputAssembler.class), mock(FileService.class), storage, permits,
                Clock.fixed(java.time.Instant.parse("2026-12-04T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")),
                mock(PlatformTransactionManager.class));
    }

    @Test void storageFailureWhileReadingTemplateIs503StorageUnavailable(CapturedOutput output) {
        when(storage.read(anyString(), anyLong())).thenThrow(new IllegalStateException("kho lỗi: Phạm Quốc Bảo"));
        assertThatThrownBy(() -> service.template(propertyId)).isInstanceOfSatisfying(DomainException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(e.getCode()).isEqualTo(ContractDocumentService.STORAGE_UNAVAILABLE);
        });
        assertThat(output.getAll()).contains("WARN").contains(propertyId.toString()).doesNotContain("Phạm Quốc Bảo");
        // chỗ đã được trả
        assertThat(permits.call(() -> "còn chỗ")).isEqualTo("còn chỗ");
    }

    @Test void errorWhileHoldingPermitIs503AndReleasesThePermit(CapturedOutput output) {
        when(storage.read(any(), anyLong())).thenThrow(new OutOfMemoryError("Java heap space"));
        assertThatThrownBy(() -> service.template(propertyId)).isInstanceOfSatisfying(DomainException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(e.getCode()).isEqualTo(FillPermits.RESOURCES_EXHAUSTED);
        });
        assertThat(output.getAll()).contains("ERROR").contains(propertyId.toString()).contains("OutOfMemoryError")
                .doesNotContain("Mẫu Phạm Quốc Bảo.docx");
        assertThat(permits.call(() -> "còn chỗ")).isEqualTo("còn chỗ");
    }

    @Test void priceDateIsClampedToEveryEndOfTheContract() {
        LocalDate today = LocalDate.parse("2026-12-04");
        LocalDate start = LocalDate.parse("2026-06-01");
        // đang chạy: hôm nay
        assertThat(ContractDocumentService.priceDate(today, start, null, null, null)).isEqualTo(today);
        // chưa bắt đầu: ngày bắt đầu
        assertThat(ContractDocumentService.priceDate(today, LocalDate.parse("2027-02-01"), null, null, null))
                .isEqualTo(LocalDate.parse("2027-02-01"));
        // ngày kết thúc đã qua
        assertThat(ContractDocumentService.priceDate(today, start, LocalDate.parse("2026-10-31"), null, null))
                .isEqualTo(LocalDate.parse("2026-10-31"));
        // đã báo trả, ngày ra đã qua (trước ngày kết thúc): ngày ra
        assertThat(ContractDocumentService.priceDate(today, start, LocalDate.parse("2027-05-31"),
                LocalDate.parse("2026-11-15"), null)).isEqualTo(LocalDate.parse("2026-11-15"));
        // đã kết thúc sớm (endedOn) trước ngày ra
        assertThat(ContractDocumentService.priceDate(today, start, null, LocalDate.parse("2026-11-15"),
                LocalDate.parse("2026-11-10"))).isEqualTo(LocalDate.parse("2026-11-10"));
        // ngày ra còn ở tương lai: hôm nay
        assertThat(ContractDocumentService.priceDate(today, start, null, LocalDate.parse("2026-12-20"), null))
                .isEqualTo(today);
    }
}
