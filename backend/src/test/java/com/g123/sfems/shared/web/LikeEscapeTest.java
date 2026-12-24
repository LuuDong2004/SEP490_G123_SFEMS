package com.g123.sfems.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.organization.School;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Gõ %, _ hay dấu gạch ngược vào ô tìm thì tìm đúng chữ đó, không thành ký tự đại diện. */
@SpringBootTest
@Transactional
class LikeEscapeTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    private boolean sqlLike(String text, String term) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT CAST(? AS text) LIKE ?", Boolean.class, text,
                ListParams.contains(term)));
    }

    @Test
    void rawSqlMatchesWildcardsLiterally() {
        assertThat(sqlLike("abc", "%")).isFalse();
        assertThat(sqlLike("giảm 50%", "%")).isTrue();
        assertThat(sqlLike("abc", "a_c")).isFalse();
        assertThat(sqlLike("ma_so", "a_s")).isTrue();
        assertThat(sqlLike("a\\b", "\\")).isTrue();
        assertThat(sqlLike("ab", "\\")).isFalse();
    }

    @Test
    void jpqlMatchesWildcardsLiterally() {
        long all = entityManager.createQuery("select count(s) from School s", Long.class).getSingleResult();
        long withPercent = jdbc.queryForObject("SELECT count(*) FROM schools WHERE strpos(name, '%') > 0", Long.class);
        long found = entityManager.createQuery("select count(s) from School s where lower(s.name) like :p", Long.class)
                .setParameter("p", ListParams.contains("%")).getSingleResult();
        assertThat(found).isEqualTo(withPercent);
        assertThat(all).isGreaterThan(withPercent);
    }

    @Test
    void foldedLikeMatchesWildcardsLiterally() {
        long withPercent = jdbc.queryForObject("SELECT count(*) FROM schools WHERE strpos(name, '%') > 0", Long.class);
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> q = cb.createQuery(Long.class);
        Root<School> root = q.from(School.class);
        q.select(cb.count(root)).where(ListParams.foldedLike(cb, root.get("name"), "%"));
        assertThat(entityManager.createQuery(q).getSingleResult()).isEqualTo(withPercent);
    }
}
