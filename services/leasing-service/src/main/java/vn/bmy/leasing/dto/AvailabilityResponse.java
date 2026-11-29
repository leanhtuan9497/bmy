package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Phòng có trống trong khoảng hỏi không. {@code conflicts}: các dòng lịch chồng khoảng hỏi (ngày bao gồm cả hai
 * đầu, {@code to} null là không thời hạn). {@code freeFrom}: ngày đầu tiên không nhỏ hơn {@code from} mà không dòng
 * lịch nào phủ; null khi một dòng không thời hạn phủ tới vô cùng.
 */
public record AvailabilityResponse(boolean available, List<Conflict> conflicts, LocalDate freeFrom) {

    public record Conflict(LocalDate from, LocalDate to) {
    }
}
