package com.swyp.invite.reminder.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SettlementReminderPolicyTest {
    @ParameterizedTest
    @CsvSource({
        "2027-01-16T18:30:00,2027-01-16T18:30:01,true",
        "2027-01-16T18:30:00,2027-01-17T00:00:00,true",
        "2027-01-16T18:30:00,2027-01-17T23:59:59,true",
        "2027-01-16T18:30:00,2027-01-16T18:30:00,false",
        "2027-01-16T18:30:00,2027-01-16T18:29:59,false",
        "2027-01-16T18:30:00,2027-01-18T00:00:00,false",
        "2027-01-16T18:30:00,2027-01-18T18:30:00,false",
        "2027-01-16T18:30:00,2027-01-16T18:30:00.1,false",
        "2027-01-16T00:00:00,2027-01-17T23:59:59,true",
        "2027-01-16T00:00:00,2027-01-18T00:00:00,false",
        "2027-01-16T23:59:59,2027-01-17T00:00:00,true"
    })
    void 한국_날짜의_당일과_다음날만_허용한다(String eventAt, String at, boolean expected) {
        assertThat(SettlementReminderPolicy.accepts(
                        LocalDateTime.parse(eventAt),
                        LocalDateTime.parse(at),
                        LocalDateTime.parse("2027-01-15T12:00:00")))
                .isEqualTo(expected);
    }
}
