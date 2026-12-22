package com.g123.sfems.module.security.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** HT-01: mã xác thực phải đủ 6 chữ số, mã thiếu số không tính vào số lần sai. */
class EmailMfaCodeFormatTest {

    @Test
    void onlySixDigitsAccepted() {
        assertThat(EmailMfaService.isSixDigits("123456")).isTrue();
        assertThat(EmailMfaService.isSixDigits(" 123456 ")).isTrue();
        assertThat(EmailMfaService.isSixDigits("123")).isFalse();
        assertThat(EmailMfaService.isSixDigits("12345a")).isFalse();
        assertThat(EmailMfaService.isSixDigits(null)).isFalse();
    }
}
