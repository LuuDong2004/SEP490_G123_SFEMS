package com.g123.sfems.domain.security.rowlevel;

/** Hai loại chính sách phân quyền dòng, khác nhau ở chỗ gắn vào đâu và ghép với nhau thế nào. */
public enum PolicyKind {

    /**
     * Gắn với một vai: vai đó thấy được những dòng nào.
     * Các vai của một tài khoản ghép bằng {@code OR}, thêm vai chỉ mở rộng chứ không làm mất dòng.
     */
    SCOPE,

    /**
     * Gắn với resource, áp cho mọi người: những dòng nào bị loại.
     * Luôn ghép bằng {@code AND}. Không gắn với vai để không ai né được bằng cách không mang vai đó.
     */
    FILTER
}
