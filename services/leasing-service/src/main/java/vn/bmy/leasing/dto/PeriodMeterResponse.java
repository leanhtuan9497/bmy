package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.MeterType;

/**
 * Một đồng hồ trong kỳ: mốc trước ({@code previous}: lần đọc kỳ liền trước của cùng hợp đồng, không thì lần đọc nhận
 * phòng; null khi chưa có mốc) và lần đọc của kỳ ({@code reading}, null khi chưa nhập).
 */
public record PeriodMeterResponse(UUID meterId, MeterType type, Previous previous, PeriodReadingResponse reading) {

    public record Previous(long value, LocalDate date) {
    }
}
