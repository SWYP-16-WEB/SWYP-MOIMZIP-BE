package com.swyp.invite.reminder.service;

import java.time.LocalDateTime;

public final class SettlementReminderPolicy {
    private SettlementReminderPolicy() {}

    public static boolean accepts(LocalDateTime eventAt, LocalDateTime reminderAt, LocalDateTime now) {
        return reminderAt.getNano() == 0
                && reminderAt.isAfter(now)
                && reminderAt.isAfter(eventAt)
                && reminderAt.isBefore(eventAt.plusHours(48))
                && !reminderAt.toLocalDate().isAfter(eventAt.toLocalDate().plusDays(1));
    }
}
