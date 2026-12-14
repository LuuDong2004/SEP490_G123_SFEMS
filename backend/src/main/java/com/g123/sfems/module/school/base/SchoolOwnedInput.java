package com.g123.sfems.module.school.base;

import com.g123.sfems.module.catalog.base.dto.CatalogInput;
import com.g123.sfems.module.catalog.base.dto.IdRef;

/** Body của dữ liệu thuộc trường: các ô chung của danh mục và trường sở hữu (không bắt buộc). */
public interface SchoolOwnedInput extends CatalogInput {

    IdRef school();
}
