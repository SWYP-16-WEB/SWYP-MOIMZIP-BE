package com.swyp.invite.event.dto;

import com.swyp.invite.event.entity.Event;
import com.swyp.invite.event.entity.EventType;
import com.swyp.invite.global.TimeConfig;
import com.swyp.invite.image.service.S3Endpoint;
import com.swyp.invite.reminder.dto.ReminderSummaryStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record MyEventDetailResponse(
        Long eventId,
        String shareCode,
        EventType eventType,
        String customEventType,
        String title,
        OffsetDateTime eventAt,
        String place,
        LocalDate rsvpDeadline,
        String photoUrl,
        String photoKey,
        Integer fee,
        String settlementInfo,
        EventStatus status,
        boolean edited,
        Long attendingCount,
        ReminderSummaryStatus settlementReminderStatus) {
    public static MyEventDetailResponse from(Event event, EventStatus status, boolean expired, Long attendingCount) {
        return from(event, status, expired, attendingCount, ReminderSummaryStatus.NONE);
    }

    public static MyEventDetailResponse from(
            Event event,
            EventStatus status,
            boolean expired,
            Long attendingCount,
            ReminderSummaryStatus settlementReminderStatus) {
        return new MyEventDetailResponse(
                event.getId(),
                event.getShareCode(),
                event.getEventType(),
                event.getEventType() == EventType.CUSTOM ? event.getEventTypeCustom() : null,
                event.getTitle(),
                event.getEventAt().atZone(TimeConfig.KST).toOffsetDateTime(),
                event.getPlace(),
                event.getRsvpDeadline(),
                event.getPhotoUrl(),
                S3Endpoint.photoKey(event.getPhotoUrl()),
                expired ? null : event.getFee(),
                expired ? null : event.getSettlementInfo(),
                status,
                event.getEditedAt() != null,
                attendingCount,
                settlementReminderStatus);
    }
}
