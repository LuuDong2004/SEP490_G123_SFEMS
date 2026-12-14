package com.g123.sfems.module.school.schoolclass;

import com.g123.sfems.domain.school.schoolclass.SchoolClass;
import com.g123.sfems.module.school.base.SchoolOwnedPolicies;
import org.springframework.stereotype.Component;

/** Phân quyền dòng của lớp học theo trường. */
@Component
public class SchoolClassPolicies extends SchoolOwnedPolicies<SchoolClass> {

    @Override
    public String resource() {
        return "school_classes";
    }

    @Override
    public Class<SchoolClass> entityClass() {
        return SchoolClass.class;
    }
}
