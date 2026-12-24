package com.g123.sfems.module.school.voucher;

import com.g123.sfems.module.catalog.base.dto.IdRef;

/** Body của mọi loại phiếu. Không gửi trường thì lấy trường của tài khoản. */
public interface VoucherRequest {

    IdRef school();

    /** Các ô chứng từ ({@link VoucherForms}), null là giữ nguyên. */
    default java.util.Map<String, Object> details() {
        return null;
    }
}
