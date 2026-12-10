package com.g123.sfems.module.school.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Cán bộ đã nghỉ (staff.active = false) không được cấp tài khoản (HT-T20), không được chọn làm chủ nhiệm hay phân công
 * mới (TC-T10) — API chặn, không chỉ hộp chọn trên giao diện.
 */
@SpringBootTest
@Transactional
class InactiveStaffTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    JwtService jwt;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;
    long school;
    long teacher;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        school = TestAccounts.school(jdbc);
        List<Long> found = jdbc.queryForList("""
                SELECT s.id FROM staff s WHERE s.school_id = ? AND s.staff_type = 'TEACHER' AND s.active
                  AND s.user_id IS NULL
                ORDER BY s.id LIMIT 1""", Long.class, school);
        Assumptions.assumeTrue(!found.isEmpty(), "Trường thử không có giáo viên chưa có tài khoản");
        teacher = found.get(0);
        jdbc.update("UPDATE staff SET active = FALSE WHERE id = ?", teacher);
    }

    @Test
    void leftStaffGetsNoAccount() throws Exception {
        MockHttpServletResponse refused = call(TestAccounts.schoolLeader(jdbc), post("/api/school/staff/" + teacher + "/account")
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\": \"SCHOOL_STAFF\"}"));
        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("đã nghỉ việc");
    }

    @Test
    void leftStaffIsNotPickedAsHomeroomTeacher() throws Exception {
        Long klass = jdbc.queryForList("""
                SELECT id FROM school_classes WHERE school_id = ? AND (homeroom_teacher_id IS NULL OR homeroom_teacher_id <> ?)
                ORDER BY id DESC LIMIT 1""", Long.class, school, teacher).stream().findFirst().orElse(null);
        Assumptions.assumeTrue(klass != null, "Trường thử chưa có lớp");
        MockHttpServletResponse refused = call(TestAccounts.schoolStaff(jdbc), patch("/api/school/school_classes/" + klass)
                .contentType(MediaType.APPLICATION_JSON).content("{\"homeroomTeacher\": {\"id\": " + teacher + "}}"));
        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("đã nghỉ việc");
    }

    @Test
    void leftStaffGetsNoNewAssignment() throws Exception {
        MockHttpServletResponse refused = call(TestAccounts.schoolStaff(jdbc), post("/api/school/staff_assignments")
                .contentType(MediaType.APPLICATION_JSON).content("{\"staff\": {\"id\": " + teacher + "}}"));
        assertThat(refused.getStatus()).as(refused.getContentAsString()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("đã nghỉ việc");
    }

    private MockHttpServletResponse call(String username, MockHttpServletRequestBuilder request) throws Exception {
        User user = users.findByUsernameOrEmail(username).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + username);
        MockHttpServletResponse response = mvc.perform(
                request.header("Authorization", "Bearer " + jwt.issueAccessToken(user, Instant.now()))).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }
}
