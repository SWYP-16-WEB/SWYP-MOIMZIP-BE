package com.swyp.invite.reminder.controller;

import static com.swyp.invite.global.security.LoginTestSupport.loginAs;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.swyp.invite.event.entity.Event;
import com.swyp.invite.event.entity.EventType;
import com.swyp.invite.event.repository.EventRepository;
import com.swyp.invite.event.service.EventTimePolicy;
import com.swyp.invite.global.security.SecurityConfig;
import com.swyp.invite.reminder.entity.Reminder;
import com.swyp.invite.reminder.entity.ReminderDispatchResult;
import com.swyp.invite.reminder.entity.ReminderType;
import com.swyp.invite.reminder.repository.ReminderRepository;
import com.swyp.invite.reminder.service.SettlementReminderService;
import com.swyp.invite.user.entity.User;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SettlementReminderController.class)
@Import({SecurityConfig.class, SettlementReminderService.class, EventTimePolicy.class})
class SettlementReminderControllerTest {
    private static final String PATH = "/api/v1/events/15/settlement-reminder";
    private static final String BODY = """
            {"reminderAt":"2027-01-17T18:00:00+09:00","title":"정산 안내","message":"정산 부탁드립니다"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EventRepository events;

    @MockitoBean
    private ReminderRepository reminders;

    @MockitoBean
    private Clock clock;

    private Event event;

    @BeforeEach
    void setup() {
        User host = new User("settlement-controller", "호스트");
        ReflectionTestUtils.setField(host, "id", 7L);
        event = Event.builder()
                .hostUser(host)
                .eventType(EventType.HOUSE_PARTY)
                .shareCode("settlement")
                .title("모임")
                .place("우리 집")
                .fee(5000)
                .eventAt(LocalDateTime.of(2027, 1, 16, 18, 30))
                .build();
        ReflectionTestUtils.setField(event, "id", 15L);
        given(clock.instant()).willReturn(Instant.parse("2027-01-17T03:00:00Z"));
        given(events.findById(15L)).willReturn(Optional.of(event));
        given(events.findByIdForUpdate(15L)).willReturn(Optional.of(event));
        given(reminders.save(any(Reminder.class))).willAnswer(call -> call.getArgument(0));
    }

    @Test
    void 예약없음은_204이고_회원호스트는_행사_다음날에도_설정한다() throws Exception {
        mvc.perform(get(PATH).with(loginAs(7L))).andExpect(status().isNoContent());
        mvc.perform(put(PATH)
                        .with(loginAs(7L))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reminderAt").value("2027-01-17T18:00:00+09:00"));
    }

    @Test
    void 익명은_401이고_CSRF없음은_403이다() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(put(PATH)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(PATH)
                        .with(loginAs(7L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
    }

    @Test
    void 타인과_관리코드는_수정권한이_없다() throws Exception {
        mvc.perform(get(PATH).with(loginAs(8L))).andExpect(status().isForbidden());
        mvc.perform(put(PATH)
                        .with(loginAs(8L))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden());
        mvc.perform(put(PATH)
                        .header("X-Host-Code", "23456789ABCDEFGH")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized());
        ReflectionTestUtils.setField(event, "hostUser", null);
        mvc.perform(get(PATH).with(loginAs(7L))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"reminderAt", "title", "message"})
    void 필수값이_없으면_400과_필드오류다(String field) throws Exception {
        String value = switch (field) {
            case "reminderAt" -> "2027-01-17T18:00:00+09:00";
            case "title" -> "정산 안내";
            default -> "정산 부탁드립니다";
        };
        mvc.perform(put(PATH)
                        .with(loginAs(7L))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("\"" + value + "\"", "null")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    @Test
    void 발송중과_완료와_기간종료_409를_구분한다() throws Exception {
        Reminder reminder =
                new Reminder(event, ReminderType.SETTLEMENT, LocalDateTime.of(2027, 1, 17, 10, 0), "기존", "원문");
        reminder.startDispatch(LocalDateTime.of(2027, 1, 17, 10, 0), 2);
        given(reminders.findByEventIdAndType(15L, ReminderType.SETTLEMENT)).willReturn(Optional.of(reminder));
        mvc.perform(put(PATH)
                        .with(loginAs(7L))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REMINDER_DISPATCH_STARTED"));
        reminder.finishDispatch(ReminderDispatchResult.PROCESSED);
        mvc.perform(put(PATH)
                        .with(loginAs(7L))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REMINDER_ALREADY_SENT"));
        given(clock.instant()).willReturn(Instant.parse("2027-01-18T09:30:00Z"));
        mvc.perform(get(PATH).with(loginAs(7L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REMINDER_CLOSED"));
        mvc.perform(put(PATH)
                        .with(loginAs(7L))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REMINDER_CLOSED"));
    }
}
