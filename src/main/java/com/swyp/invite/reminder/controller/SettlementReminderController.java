package com.swyp.invite.reminder.controller;

import com.swyp.invite.global.docs.ApiErrors;
import com.swyp.invite.global.error.ErrorCode;
import com.swyp.invite.global.security.LoginUser;
import com.swyp.invite.reminder.dto.ReminderResponse;
import com.swyp.invite.reminder.dto.ReminderWriteRequest;
import com.swyp.invite.reminder.service.SettlementReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "정산 리마인드")
@RestController
@RequestMapping("/api/v1/events/{eventId}/settlement-reminder")
@SecurityRequirement(name = "session")
@RequiredArgsConstructor
public class SettlementReminderController {
    private final SettlementReminderService service;

    @Operation(summary = "정산 리마인드 조회", description = "회원 호스트 전용. 행사 시작 +48시간부터 409")
    @ApiResponse(responseCode = "200", description = "설정한 정산 리마인드")
    @ApiResponse(responseCode = "204", description = "설정한 적이 없음", content = @Content)
    @ApiErrors({ErrorCode.UNAUTHENTICATED, ErrorCode.FORBIDDEN, ErrorCode.EVENT_NOT_FOUND, ErrorCode.REMINDER_CLOSED})
    @GetMapping
    public ResponseEntity<ReminderResponse> get(
            @PathVariable Long eventId, @AuthenticationPrincipal LoginUser loginUser) {
        return service.get(eventId, loginUser.userId())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(
            summary = "정산 리마인드 설정",
            description =
                    "회원 호스트 전용. 신규 예약은 참가비 또는 정산정보 필수. 기존 미발송 예약은 둘 다 없어도 수정 가능. 행사 시작 후 당일 또는 다음 날이며 지금보다 미래, +48시간 미만")
    @ApiErrors({
        ErrorCode.VALIDATION_FAILED,
        ErrorCode.UNAUTHENTICATED,
        ErrorCode.FORBIDDEN,
        ErrorCode.CSRF_TOKEN_INVALID,
        ErrorCode.EVENT_NOT_FOUND,
        ErrorCode.REMINDER_CLOSED,
        ErrorCode.REMINDER_ALREADY_SENT,
        ErrorCode.REMINDER_DISPATCH_STARTED
    })
    @PutMapping
    public ReminderResponse put(
            @PathVariable Long eventId,
            @AuthenticationPrincipal LoginUser loginUser,
            @Valid @RequestBody ReminderWriteRequest request) {
        return service.put(eventId, loginUser.userId(), request);
    }
}
