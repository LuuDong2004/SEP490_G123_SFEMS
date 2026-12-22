package com.g123.sfems.module.school.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Luật ô của phiếu kiểm kê ghi trên bản ghi yêu cầu, chạy bằng bộ kiểm Bean Validation. */
class InventoryFieldRuleTest {

    final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> messages(Object request) {
        return validator.validate(request).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    private static InventorySessionApi.Patch concludedBy(String name) {
        return new InventorySessionApi.Patch(null, null, null, null, null, name, null, null, null);
    }

    @Test
    void concludedByNeedsTwoLetters() {
        assertThat(messages(concludedBy("A"))).contains("Người kết luận tối thiểu 2 ký tự");
        assertThat(messages(concludedBy("An"))).isEmpty();
    }

    @Test
    void facilityNoteCapsAt255() {
        assertThat(messages(new InventoryFacilityApi.LineUpdate(null, null, null, "a".repeat(256))))
                .contains("Ghi chú tối đa 255 ký tự");
        assertThat(messages(new InventoryFacilityApi.LineUpdate(null, null, null, "a".repeat(255)))).isEmpty();
    }
}
