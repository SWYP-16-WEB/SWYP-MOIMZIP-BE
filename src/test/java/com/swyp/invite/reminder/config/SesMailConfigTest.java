package com.swyp.invite.reminder.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.swyp.invite.reminder.service.ReminderEmailSender;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.SesV2Exception;

class SesMailConfigTest {
    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(SesMailConfig.class);
    private final ApplicationContextRunner enabledRunner = runner.withPropertyValues(
            "app.mail.ses.enabled=true",
            "app.mail.ses.region=ap-northeast-2",
            "app.mail.ses.from-email=sender@example.com");

    @Test
    void 기본_비활성화이면_발신주소나_AWS설정_없이_시작한다() {
        runner.run(context -> {
            assertThat(context)
                    .hasNotFailed()
                    .doesNotHaveBean(SesV2Client.class)
                    .doesNotHaveBean(ReminderEmailSender.class);
        });
    }

    @Test
    void 명시적으로_비활성화하면_메일_설정은_필요없다() {
        runner.withPropertyValues("app.mail.ses.enabled=false")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(ReminderEmailSender.class));
    }

    @Test
    void 활성화하면_클라이언트와_전송_빈을_만든다() {
        runner.withPropertyValues(
                        "app.mail.ses.enabled=true",
                        "app.mail.ses.region=ap-northeast-2",
                        "app.mail.ses.from-email=sender@example.com")
                .run(context -> assertThat(context)
                        .hasNotFailed()
                        .hasSingleBean(SesV2Client.class)
                        .hasSingleBean(ReminderEmailSender.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-an-address", "sender@example.com\r\nBcc:other@example.com"})
    void 활성화_상태에서_발신주소가_없거나_잘못되면_시작에_실패한다(String from) {
        runner.withPropertyValues(
                        "app.mail.ses.enabled=true",
                        "app.mail.ses.region=ap-northeast-2",
                        "app.mail.ses.from-email=" + from)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void 활성화_상태에서_리전이_없으면_시작에_실패한다() {
        runner.withPropertyValues("app.mail.ses.enabled=true", "app.mail.ses.from-email=sender@example.com")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void SES_키가_둘_다_있으면_SES_클라이언트가_그_키를_쓴다() {
        enabledRunner
                .withPropertyValues(
                        "app.mail.ses.access-key-id=ses-test-id", "app.mail.ses.secret-access-key=ses-test-secret")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var credentials = context.getBean(SesV2Client.class)
                            .serviceClientConfiguration()
                            .credentialsProvider()
                            .resolveIdentity()
                            .join();
                    assertThat(credentials.accessKeyId()).isEqualTo("ses-test-id");
                    assertThat(credentials.secretAccessKey()).isEqualTo("ses-test-secret");
                    assertThat(context.getBean(SesMailProperties.class).toString())
                            .doesNotContain("ses-test-id", "ses-test-secret");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void SES_키가_둘_다_비면_기본_자격_증명_체인을_쓴다(String blank) {
        enabledRunner
                .withPropertyValues("app.mail.ses.access-key-id=" + blank, "app.mail.ses.secret-access-key=" + blank)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(SesV2Client.class)
                                    .serviceClientConfiguration()
                                    .credentialsProvider())
                            .isInstanceOf(DefaultCredentialsProvider.class);
                });
    }

    @ParameterizedTest
    @CsvSource({"ses-test-id,''", "'',ses-test-secret"})
    void SES_키가_하나만_있으면_키_값을_드러내지_않고_시작에_실패한다(String id, String secret) {
        enabledRunner
                .withPropertyValues("app.mail.ses.access-key-id=" + id, "app.mail.ses.secret-access-key=" + secret)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining("SES_ACCESS_KEY_ID와 SES_SECRET_ACCESS_KEY는 둘 다 넣거나 둘 다 비워야 합니다");
                    StringWriter trace = new StringWriter();
                    context.getStartupFailure().printStackTrace(new PrintWriter(trace));
                    assertThat(trace.toString()).doesNotContain("ses-test-id", "ses-test-secret");
                });
    }

    @Test
    void SES_키로_서명하고_503응답도_SDK에서_자동_재전송하지_않는다() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<String> authorization = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getRequestBody().readAllBytes();
            byte[] response = "{\"message\":\"temporary failure\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(503, response.length);
            try (var out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        try (SesV2Client client = SesMailConfig.clientBuilder(
                        new SesMailProperties("ap-northeast-2", "sender@example.com", "ses-test-id", "ses-test-secret"))
                .endpointOverride(
                        URI.create("http://127.0.0.1:" + server.getAddress().getPort()))
                .build()) {
            ReminderEmailSender sender = new ReminderEmailSender(client, "sender@example.com");
            assertThatThrownBy(() -> sender.send("guest@example.com", "제목", "본문"))
                    .isInstanceOf(SesV2Exception.class);
            assertThat(calls).hasValue(1);
            assertThat(authorization.get()).contains("Credential=ses-test-id/");
        } finally {
            server.stop(0);
        }
    }
}
