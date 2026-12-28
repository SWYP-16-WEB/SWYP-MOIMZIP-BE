package com.swyp.invite.reminder.config;

import static org.springframework.util.StringUtils.hasText;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.mail.ses")
public record SesMailProperties(
        @NotBlank String region, @NotBlank @Email String fromEmail, String accessKeyId, String secretAccessKey) {

    @AssertTrue(message = "SES_ACCESS_KEY_ID와 SES_SECRET_ACCESS_KEY는 둘 다 넣거나 둘 다 비워야 합니다")
    public boolean isCredentialsPaired() {
        return hasText(accessKeyId) == hasText(secretAccessKey);
    }

    boolean hasCredentials() {
        return hasText(accessKeyId) && hasText(secretAccessKey);
    }

    @Override
    public String toString() {
        return "SesMailProperties[region=" + region + ", fromEmail=" + fromEmail + ", hasCredentials="
                + hasCredentials() + "]";
    }
}
