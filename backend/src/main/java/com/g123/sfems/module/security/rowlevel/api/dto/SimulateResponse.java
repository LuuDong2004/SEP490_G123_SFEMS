package com.g123.sfems.module.security.rowlevel.api.dto;

/**
 * Kết quả thử. {@code evaluatedAs} có ba giá trị: {@code UNKNOWN} (thường do khoá ngoại null) cũng bị từ chối nhưng báo
 * riêng để dễ tìm nguyên nhân.
 *
 * @param failedAt điều kiện không thoả, ở dạng đã biên dịch
 * @param because  lý do bằng lời
 */
public record SimulateResponse(
        boolean allowed,
        String evaluatedAs,
        String failedAt,
        String because) {
}
