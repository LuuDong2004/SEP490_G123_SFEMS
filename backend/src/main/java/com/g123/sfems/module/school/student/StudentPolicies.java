package com.g123.sfems.module.school.student;

import com.g123.sfems.domain.school.student.Student;
import com.g123.sfems.module.school.base.SchoolOwnedPolicies;
import org.springframework.stereotype.Component;

/** Phân quyền dòng của học sinh theo trường. Chỉ vai trò của trường có chính sách, vai trò khác không thấy dòng nào. */
@Component
public class StudentPolicies extends SchoolOwnedPolicies<Student> {

    @Override
    public String resource() {
        return "students";
    }

    @Override
    public Class<Student> entityClass() {
        return Student.class;
    }
}
