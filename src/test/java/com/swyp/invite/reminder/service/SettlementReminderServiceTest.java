package com.swyp.invite.reminder.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.swyp.invite.event.dto.EventCreateRequest;
import com.swyp.invite.event.dto.EventCreateResponse;
import com.swyp.invite.event.dto.EventStatus;
import com.swyp.invite.event.dto.EventUpdateRequest;
import com.swyp.invite.event.dto.MyEventsRequest;
import com.swyp.invite.event.entity.Event;
import com.swyp.invite.event.entity.EventType;
import com.swyp.invite.event.service.EventService;
import com.swyp.invite.event.service.MyEventService;
import com.swyp.invite.global.EntityTestSupport;
import com.swyp.invite.global.TimeConfig;
import com.swyp.invite.global.error.ApiException;
import com.swyp.invite.global.error.ErrorCode;
import com.swyp.invite.reminder.dto.ReminderSummaryStatus;
import com.swyp.invite.reminder.dto.ReminderWriteRequest;
import com.swyp.invite.reminder.entity.Reminder;
import com.swyp.invite.reminder.entity.ReminderDispatchResult;
import com.swyp.invite.reminder.entity.ReminderType;
import com.swyp.invite.reminder.repository.ReminderRepository;
import com.swyp.invite.user.entity.User;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class SettlementReminderServiceTest extends EntityTestSupport {
    private static final LocalDateTime EVENT_AT = LocalDateTime.of(2027, 1, 16, 18, 30);

    @Autowired
    private SettlementReminderService service;

    @Autowired
    private ReminderService eventReminders;

    @Autowired
    private ReminderRepository reminders;

    @Autowired
    private EventService events;

    @Autowired
    private MyEventService myEvents;

    @MockitoBean
    private Clock clock;

    private User host;
    private Event event;

    @BeforeEach
    void setUp() {
        now(EVENT_AT.minusMinutes(30));
        host = persist(new User("settlement-host", "호스트"));
        event = persist(memberEvent(host, "settlement-event")
                .eventAt(EVENT_AT)
                .fee(5000)
                .build());
        em.flush();
    }

    @Test
    void 행사전_예약과_정산_예약을_독립적으로_저장한다() {
        assertThat(service.get(event.getId(), host.getId())).isEmpty();
        var ordinary = eventReminders.put(event.getId(), host.getId(), request(EVENT_AT.minusMinutes(10)));
        var settlement = service.put(event.getId(), host.getId(), request(EVENT_AT.plusMinutes(10)));
        em.flush();
        em.clear();
        assertThat(reminders.findAllByEventId(event.getId())).hasSize(2);
        assertThat(eventReminders.get(event.getId(), host.getId())).contains(ordinary);
        assertThat(service.get(event.getId(), host.getId())).contains(settlement);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 생성할_때는_회원과_라이트_모두_두_예약을_저장한다(boolean member) {
        var before = request(EVENT_AT.minusMinutes(10));
        var after = request(EVENT_AT.plusMinutes(10));
        EventCreateResponse created = events.create(
                member ? host.getId() : null,
                new EventCreateRequest(
                        EventType.HOUSE_PARTY,
                        null,
                        "정산 모임",
                        EVENT_AT.atZone(TimeConfig.KST).toOffsetDateTime(),
                        "우리 집",
                        null,
                        BigDecimal.valueOf(5000),
                        null,
                        null,
                        null,
                        before,
                        after));
        em.flush();
        assertThat(reminders.findAllByEventId(created.eventId()))
                .extracting(Reminder::getType)
                .containsExactlyInAnyOrder(ReminderType.EVENT, ReminderType.SETTLEMENT);
        assertThat(created.hostCode() == null).isEqualTo(member);
    }

    @Test
    void 다음날_완료된_모임에도_미래_예약을_설정하고_수정할_수_있다() {
        now(EVENT_AT.toLocalDate().plusDays(1).atTime(0, 0));
        service.put(
                event.getId(),
                host.getId(),
                request(EVENT_AT.toLocalDate().plusDays(1).atTime(10, 0)));
        var changed = service.put(
                event.getId(),
                host.getId(),
                request(EVENT_AT.toLocalDate().plusDays(1).atTime(23, 59, 59)));
        assertThat(myEvents.getEvent(event.getId(), host.getId()).status()).isEqualTo(EventStatus.DONE);
        assertThat(service.get(event.getId(), host.getId())).contains(changed);
        assertThat(reminders.findAllByEventId(event.getId())).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "2027-01-16T18:30:00+09:00",
                "2027-01-16T18:29:59+09:00",
                "2027-01-18T00:00:00+09:00",
                "2027-01-18T18:30:00+09:00",
                "2027-01-16T19:00:00.1+09:00"
            })
    void 시간_범위_밖이면_기존_예약을_덮어쓰지_않는다(String invalid) {
        var saved = service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(1)));
        expect(
                () -> service.put(
                        event.getId(),
                        host.getId(),
                        new ReminderWriteRequest(OffsetDateTime.parse(invalid), "변경", "변경")),
                ErrorCode.VALIDATION_FAILED);
        assertThat(service.get(event.getId(), host.getId())).contains(saved);
    }

    @Test
    void 과거와_현재_예약시각은_거절하고_UTC_요청은_한국_시각으로_저장한다() {
        now(EVENT_AT.plusHours(1));
        expect(
                () -> service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(1))),
                ErrorCode.VALIDATION_FAILED);
        var saved = service.put(
                event.getId(),
                host.getId(),
                new ReminderWriteRequest(OffsetDateTime.parse("2027-01-16T11:00:00Z"), "정산", "본문"));
        assertThat(saved.reminderAt()).isEqualTo(OffsetDateTime.parse("2027-01-16T20:00:00+09:00"));
    }

    @Test
    void 신규_예약은_참가비와_정산정보가_모두_없으면_거절한다() {
        Event empty =
                persist(memberEvent(host, "no-financial").eventAt(EVENT_AT).build());
        expect(
                () -> service.put(empty.getId(), host.getId(), request(EVENT_AT.plusHours(1))),
                ErrorCode.VALIDATION_FAILED);
        Event infoOnly = persist(memberEvent(host, "info-only")
                .eventAt(EVENT_AT)
                .settlementInfo("정산 안내")
                .build());
        assertThat(service.put(infoOnly.getId(), host.getId(), request(EVENT_AT.plusHours(1))))
                .isNotNull();
    }

    @Test
    void 참가비와_정산정보를_삭제해도_기존_정산예약을_수정할_수_있다() {
        Event financial = persist(memberEvent(host, "financial-settlement")
                .eventAt(EVENT_AT)
                .fee(5000)
                .settlementInfo("정산 안내")
                .build());
        Long eventId = financial.getId();
        service.put(eventId, host.getId(), request(EVENT_AT.plusHours(1)));
        Long reminderId = reminders
                .findByEventIdAndType(eventId, ReminderType.SETTLEMENT)
                .orElseThrow()
                .getId();
        var updated = events.update(
                eventId,
                host.getId(),
                new EventUpdateRequest(
                        "변경", EVENT_AT.atZone(TimeConfig.KST).toOffsetDateTime(), "우리 집", null, null, null, null));
        assertThat(updated.fee()).isNull();
        assertThat(updated.settlementInfo()).isNull();
        assertThat(updated.settlementReminderStatus()).isEqualTo(ReminderSummaryStatus.PENDING);
        em.flush();
        em.clear();

        now(EVENT_AT.plusMinutes(30));
        var changed = service.put(
                eventId,
                host.getId(),
                new ReminderWriteRequest(
                        EVENT_AT.plusHours(2).atZone(TimeConfig.KST).toOffsetDateTime(), "변경된 제목", "변경된 본문"));
        em.flush();
        em.clear();
        assertThat(service.get(eventId, host.getId())).contains(changed);
        assertThat(changed.title()).isEqualTo("변경된 제목");
        assertThat(changed.message()).isEqualTo("변경된 본문");
        assertThat(changed.reminderAt())
                .isEqualTo(EVENT_AT.plusHours(2).atZone(TimeConfig.KST).toOffsetDateTime());
        assertThat(reminders.findAllByEventId(eventId))
                .singleElement()
                .satisfies(reminder -> assertThat(reminder.getId()).isEqualTo(reminderId));
    }

    @Test
    void 다른_회원과_라이트는_생성후_API를_이용할_수_없다() {
        Event light = persist(
                lightEvent("light-settlement").eventAt(EVENT_AT).fee(5000).build());
        expect(() -> service.get(event.getId(), host.getId() + 1), ErrorCode.FORBIDDEN);
        expect(() -> service.put(event.getId(), host.getId() + 1, request(EVENT_AT.plusHours(1))), ErrorCode.FORBIDDEN);
        expect(() -> service.get(light.getId(), host.getId()), ErrorCode.FORBIDDEN);
        expect(() -> service.put(light.getId(), host.getId(), request(EVENT_AT.plusHours(1))), ErrorCode.FORBIDDEN);
        expect(() -> service.get(Long.MAX_VALUE, host.getId()), ErrorCode.EVENT_NOT_FOUND);
    }

    @Test
    void 발송시작후와_완료후_수정은_409이고_원문을_유지한다() {
        var saved = service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(1)));
        Reminder reminder = reminders
                .findByEventIdAndType(event.getId(), ReminderType.SETTLEMENT)
                .orElseThrow();
        reminder.startDispatch(EVENT_AT.plusHours(1), 2);
        expect(
                () -> service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(2))),
                ErrorCode.REMINDER_DISPATCH_STARTED);
        reminder.finishDispatch(ReminderDispatchResult.PROCESSED);
        expect(
                () -> service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(2))),
                ErrorCode.REMINDER_ALREADY_SENT);
        assertThat(service.get(event.getId(), host.getId())).contains(saved);
    }

    @Test
    void 사십팔시간부터_GET과_PUT은_닫힌다() {
        service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(1)));
        now(EVENT_AT.plusHours(48));
        expect(() -> service.get(event.getId(), host.getId()), ErrorCode.REMINDER_CLOSED);
        expect(
                () -> service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(49))),
                ErrorCode.REMINDER_CLOSED);
    }

    @Test
    void API09_목록과_상세는_NONE_PENDING_SENT를_반환한다() {
        assertStatus(ReminderSummaryStatus.NONE);
        service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(1)));
        assertStatus(ReminderSummaryStatus.PENDING);
        reminders
                .findByEventIdAndType(event.getId(), ReminderType.SETTLEMENT)
                .orElseThrow()
                .finishDispatch(ReminderDispatchResult.PROCESSED);
        assertStatus(ReminderSummaryStatus.SENT);
    }

    @Test
    void 행사일시_변경은_두_종류의_미발송_예약을_초기화한다() {
        eventReminders.put(event.getId(), host.getId(), request(EVENT_AT.minusMinutes(10)));
        service.put(event.getId(), host.getId(), request(EVENT_AT.plusHours(1)));
        events.update(
                event.getId(),
                host.getId(),
                new EventUpdateRequest(
                        "변경",
                        EVENT_AT.plusDays(2).atZone(TimeConfig.KST).toOffsetDateTime(),
                        "우리 집",
                        null,
                        BigDecimal.valueOf(5000),
                        null,
                        null));
        em.flush();
        assertThat(reminders.findAllByEventId(event.getId())).isEmpty();
        assertStatus(ReminderSummaryStatus.NONE);
    }

    private void assertStatus(ReminderSummaryStatus expected) {
        assertThat(myEvents.getEvent(event.getId(), host.getId()).settlementReminderStatus())
                .isEqualTo(expected);
        assertThat(myEvents.getEvents(host.getId(), new MyEventsRequest(null, 0, 10))
                        .items())
                .filteredOn(item -> item.eventId().equals(event.getId()))
                .singleElement()
                .satisfies(item -> assertThat(item.settlementReminderStatus()).isEqualTo(expected));
    }

    private ReminderWriteRequest request(LocalDateTime at) {
        return new ReminderWriteRequest(at.atZone(TimeConfig.KST).toOffsetDateTime(), "정산 안내", "정산 부탁드립니다");
    }

    private void now(LocalDateTime now) {
        given(clock.instant()).willReturn(now.atZone(TimeConfig.KST).toInstant());
    }

    private void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }
}
