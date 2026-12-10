package com.g123.sfems.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Câu báo khoảng hợp lệ phải đúng với luật (TC-X02): diện tích, sức chứa của phòng và diện tích sàn khối nhà phải lớn hơn
 * 0, nên câu báo không được nói "từ 0" — nhập 0 theo câu báo rồi lại bị chặn.
 */
class PositiveNumberRuleTest {

    @Test
    void roomAreaRangeSaysWhatIsAccepted() {
        assertThat(NumberRule.ROOM_AREA.violation(new BigDecimal("-5"))).isEqualTo("phải từ 0,01 đến 10.000");
        assertThat(NumberRule.ROOM_AREA.violation(BigDecimal.ZERO)).isEqualTo("phải từ 0,01 đến 10.000");
        assertThat(NumberRule.ROOM_AREA.violation(new BigDecimal("0.01"))).isNull();
    }

    @Test
    void capacityAndFloorAreaStartAboveZero() {
        assertThat(NumberRule.CAPACITY.violation(BigDecimal.ZERO)).isEqualTo("phải từ 1 đến 2.000");
        assertThat(NumberRule.CAPACITY.violation(BigDecimal.ONE)).isNull();
        assertThat(NumberRule.POSITIVE_AREA.violation(BigDecimal.ZERO)).isEqualTo("phải từ 0,01 đến 1.000.000");
    }
}
