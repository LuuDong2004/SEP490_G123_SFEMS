package com.g123.sfems.module.security.rowlevel.api.dto;

import jakarta.validation.constraints.NotNull;

/** Thử xem một tài khoản có làm được thao tác này trên một bản ghi không. */
public record SimulateRequest(
        @NotNull(message = "Vui lòng chọn chức năng áp dụng") String resource,
        @NotNull(message = "Vui lòng chọn thao tác") String action,
        @NotNull(message = "Vui lòng chọn tài khoản") Long userId,
        @NotNull(message = "Vui lòng chọn bản ghi") Long recordId) {
}
