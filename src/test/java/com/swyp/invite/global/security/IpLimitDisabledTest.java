package com.swyp.invite.global.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.swyp.invite.global.error.ApiException;
import com.swyp.invite.global.error.ErrorCode;
import com.swyp.invite.image.controller.ImageUploadController;
import com.swyp.invite.image.dto.ImageUploadResponse;
import com.swyp.invite.image.service.ImageUploadService;
import com.swyp.invite.reminder.controller.ReminderController;
import com.swyp.invite.reminder.service.ReminderService;
import com.swyp.invite.rsvp.controller.HostRsvpController;
import com.swyp.invite.rsvp.service.HostRsvpService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = {HostRsvpController.class, ReminderController.class, ImageUploadController.class},
        properties = "PROXY_SECRET=")
@Import({SecurityConfig.class, HostCodeAttemptLimiter.class, ClientIp.class})
class IpLimitDisabledTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HostRsvpService hostRsvpService;

    @MockitoBean
    private ReminderService reminderService;

    @MockitoBean
    private ImageUploadService imageUploadService;

    @Test
    void 관리_코드를_서른번_넘게_틀려도_막지_않는다() throws Exception {
        ApiException invalid = new ApiException(ErrorCode.HOST_CODE_INVALID);
        given(hostRsvpService.getRsvps(anyString())).willThrow(invalid);
        given(reminderService.getByHostCode(anyString())).willThrow(invalid);
        given(reminderService.putByHostCode(anyString(), any())).willThrow(invalid);
        String body = """
                {"reminderAt":"2027-01-15T12:00:00+09:00","title":"제목","message":"본문"}
                """;

        for (int i = 0; i < 31; i++) {
            mvc.perform(get("/api/v1/host/rsvps").header("X-Host-Code", "wrong"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(get("/api/v1/host/reminder").header("X-Host-Code", "wrong"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(put("/api/v1/host/reminder")
                            .header("X-Host-Code", "wrong")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void 사진_업로드_주소를_백번_넘게_받아도_막지_않는다() throws Exception {
        given(imageUploadService.issueUploadUrl(any())).willReturn(new ImageUploadResponse("upload", "key", "photo"));

        for (int i = 0; i < 101; i++) {
            mvc.perform(post("/api/v1/images")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"size\":1024}"))
                    .andExpect(status().isCreated());
        }
    }
}
