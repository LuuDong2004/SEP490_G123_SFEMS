package com.g123.sfems.module.catalog.schoolyear;

import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;

/**
 * Một năm học vừa thành năm hiện hành. Phát trong transaction ghi năm học, nơi nghe dùng
 * {@code @TransactionalEventListener(BEFORE_COMMIT)} để năm học đã có id.
 */
public record SchoolYearActivated(SchoolYear year) {
}
