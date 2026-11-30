package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.MeterType;

/**
 * Một đồng hồ trong kỳ: mốc trước ({@code previous}: lần đọc kỳ liền trước của cùng hợp đồng, không thì lần đọc nhận
 * phòng; null khi chưa có mốc) và lần đọc của kỳ ({@code reading}, null khi chưa nhập). {@code staleReading}: kỳ đã có
 * lần đọc của đồng hồ này nhưng nó thuộc khách trước (phòng đổi khách trong kỳ); lần đọc đó không hiện
 * ({@code reading} null), coi như chưa đọc; nhập lại thì ghi đè, gửi {@code staleReadingVersion} (phiên bản của dòng đã
 * lưu, null khi không có lần đọc cũ) làm {@code version} (Q-41).
 */
public record PeriodMeterResponse(UUID meterId, MeterType type, Previous previous, PeriodReadingResponse reading,
                                  boolean staleReading, Long staleReadingVersion) {

    public record Previous(long value, LocalDate date) {
    }
}
