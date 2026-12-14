package com.g123.sfems.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.util.LinkedMultiValueMap;

/** Sắp theo cột có giá trị trùng luôn kèm {@code id} làm khoá phụ, để chuyển trang không lặp / mất dòng (BL-07). */
class ListParamsStableSortTest {

    @Test
    void sortEndsWithId() {
        LinkedMultiValueMap<String, String> raw = new LinkedMultiValueMap<>();
        raw.add("_sort", "status");
        raw.add("_order", "desc");
        Sort sort = new ListParams(raw).pageable(Set.of("status"), Sort.by("name")).getSort();
        assertThat(sort.toList()).containsExactly(Sort.Order.desc("status"), Sort.Order.asc("id"));

        Sort fallback = new ListParams(new LinkedMultiValueMap<>()).pageable(Set.of(), Sort.by("name")).getSort();
        assertThat(fallback.toList()).containsExactly(Sort.Order.asc("name"), Sort.Order.asc("id"));

        raw.set("_sort", "id");
        assertThat(new ListParams(raw).pageable(Set.of("id"), Sort.unsorted()).getSort().toList())
                .containsExactly(Sort.Order.desc("id"));
    }
}
