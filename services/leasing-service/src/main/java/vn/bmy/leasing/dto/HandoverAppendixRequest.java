package vn.bmy.leasing.dto;

import java.time.LocalDate;

/** Thân lập phụ lục; {@code performedOn} bỏ trống là hôm nay. */
public record HandoverAppendixRequest(LocalDate performedOn) {
}
