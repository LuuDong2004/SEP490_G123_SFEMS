package com.g123.sfems.module.security.rowlevel.api.dto;

import java.util.List;

/**
 * Bảng phủ chính sách phạm vi dòng: mỗi resource, vai nào có chính sách cho thao tác nào. Để thấy vai chưa có phạm vi mà
 * mặc định lại là {@link com.g123.sfems.shared.security.rowlevel.DefaultScope#FULL}, tức là thấy mọi dòng.
 */
public record CoverageResponse(List<Resource> resources) {

    public record Resource(String resource, String defaultScope, List<Cell> cells) {
    }

    /**
     * @param risk {@code OK}: đã có phạm vi. {@code UNRESTRICTED}: chưa có, mặc định {@code FULL} nên thấy hết.
     *             {@code CLOSED}: chưa có, mặc định {@code NONE} nên không thấy gì
     */
    public record Cell(String role, String action, boolean hasScope, String risk) {
    }
}
