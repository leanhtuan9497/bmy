package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

import vn.bmy.leasing.entity.HandoverKind;

/** Thân lập biên bản bàn giao; {@code performedOn} bỏ trống là hôm nay. */
public record HandoverCreateRequest(
        @NotNull(message = "Thiếu loại biên bản") HandoverKind kind,
        LocalDate performedOn) {
}
