package com.swyp.invite.reminder.entity;

import java.time.LocalDateTime;

public enum ReminderType {
    EVENT,
    SETTLEMENT;

    public LocalDateTime deadline(LocalDateTime eventAt) {
        return this == SETTLEMENT ? eventAt.plusHours(48) : eventAt;
    }

    public DeliveryFailureCode closedFailure() {
        return this == SETTLEMENT ? DeliveryFailureCode.EVENT_EXPIRED : DeliveryFailureCode.EVENT_STARTED;
    }

    public ReminderDispatchResult closedResult() {
        return this == SETTLEMENT ? ReminderDispatchResult.EVENT_EXPIRED : ReminderDispatchResult.EVENT_STARTED;
    }
}
