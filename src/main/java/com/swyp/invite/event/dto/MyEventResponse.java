package com.swyp.invite.event.dto;

import com.swyp.invite.event.entity.Event;
import com.swyp.invite.event.entity.EventType;
import com.swyp.invite.global.TimeConfig;
import com.swyp.invite.reminder.dto.ReminderSummaryStatus;
import java.time.OffsetDateTime;

public record MyEventResponse(
        Long eventId,
        EventType eventType,
        String customEventType,
        String title,
        OffsetDateTime eventAt,
        EventStatus status,
        ReminderSummaryStatus settlementReminderStatus) {
    public static MyEventResponse from(Event event, EventStatus status) {
        return from(event, status, ReminderSummaryStatus.NONE);
    }

    public static MyEventResponse from(
            Event event, EventStatus status, ReminderSummaryStatus settlementReminderStatus) {
        return new MyEventResponse(
                event.getId(),
                event.getEventType(),
                event.getEventType() == EventType.CUSTOM ? event.getEventTypeCustom() : null,
                event.getTitle(),
                event.getEventAt().atZone(TimeConfig.KST).toOffsetDateTime(),
                status,
                settlementReminderStatus);
    }
}
