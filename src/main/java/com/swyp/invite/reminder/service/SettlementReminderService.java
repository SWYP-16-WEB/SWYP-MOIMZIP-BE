package com.swyp.invite.reminder.service;

import com.swyp.invite.event.entity.Event;
import com.swyp.invite.event.repository.EventRepository;
import com.swyp.invite.event.service.EventTimePolicy;
import com.swyp.invite.global.TimeConfig;
import com.swyp.invite.global.error.ApiException;
import com.swyp.invite.global.error.ErrorCode;
import com.swyp.invite.reminder.dto.ReminderResponse;
import com.swyp.invite.reminder.dto.ReminderWriteRequest;
import com.swyp.invite.reminder.entity.Reminder;
import com.swyp.invite.reminder.entity.ReminderStatus;
import com.swyp.invite.reminder.entity.ReminderType;
import com.swyp.invite.reminder.repository.ReminderRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SettlementReminderService {
    private final EventRepository events;
    private final ReminderRepository reminders;
    private final EventTimePolicy timePolicy;

    @Transactional(readOnly = true)
    public Optional<ReminderResponse> get(Long eventId, Long userId) {
        Event event = owned(events.findById(eventId), userId);
        requireOpen(event);
        return reminders.findByEventIdAndType(eventId, ReminderType.SETTLEMENT).map(ReminderResponse::from);
    }

    @Transactional
    public ReminderResponse put(Long eventId, Long userId, ReminderWriteRequest request) {
        Event event = owned(events.findByIdForUpdate(eventId), userId);
        return save(event, request);
    }

    @Transactional
    public ReminderResponse create(Event event, ReminderWriteRequest request) {
        return save(event, request);
    }

    private Event owned(Optional<Event> result, Long userId) {
        Event event = result.orElseThrow(() -> new ApiException(ErrorCode.EVENT_NOT_FOUND));
        if (event.getHostUser() == null || !event.getHostUser().getId().equals(userId)) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
        return event;
    }

    private LocalDateTime requireOpen(Event event) {
        LocalDateTime now = timePolicy.now();
        if (!now.isBefore(event.getEventAt().plusHours(48))) {
            throw new ApiException(ErrorCode.REMINDER_CLOSED);
        }
        return now;
    }

    private ReminderResponse save(Event event, ReminderWriteRequest request) {
        LocalDateTime now = requireOpen(event);
        Optional<Reminder> existing = reminders.findByEventIdAndType(event.getId(), ReminderType.SETTLEMENT);
        if (existing.isPresent() && existing.get().getStatus() == ReminderStatus.SENT) {
            throw new ApiException(ErrorCode.REMINDER_ALREADY_SENT);
        }
        if (existing.isPresent() && existing.get().getDispatchStartedAt() != null) {
            throw new ApiException(ErrorCode.REMINDER_DISPATCH_STARTED);
        }
        if (existing.isEmpty() && event.getFee() == null && event.getSettlementInfo() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "settlementReminder", "참가비 또는 정산정보를 입력해 주세요");
        }
        LocalDateTime at =
                request.reminderAt().atZoneSameInstant(TimeConfig.KST).toLocalDateTime();
        if (!SettlementReminderPolicy.accepts(event.getEventAt(), at, now)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "reminderAt", "행사 시작 후 당일 또는 다음 날의 미래 시각을 선택해 주세요");
        }
        Reminder reminder = existing.orElseGet(() ->
                reminders.save(new Reminder(event, ReminderType.SETTLEMENT, at, request.title(), request.message())));
        if (existing.isPresent()) {
            reminder.update(at, request.title(), request.message());
        }
        return ReminderResponse.from(reminder);
    }
}
