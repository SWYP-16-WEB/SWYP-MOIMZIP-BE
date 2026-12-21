package com.swyp.invite.event.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.swyp.invite.event.repository.EventRepository;
import com.swyp.invite.event.service.EventRetentionDeleteJob;
import com.swyp.invite.event.service.EventRetentionDeleteService;
import com.swyp.invite.event.service.EventTimePolicy;
import com.swyp.invite.image.service.S3PhotoDeletionService;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.s3.S3Client;

class EventRetentionDeleteConfigTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(EventRetentionDeleteConfig.class)
            .withBean(EventRepository.class, () -> mock(EventRepository.class))
            .withBean(EventRetentionDeleteService.class, () -> mock(EventRetentionDeleteService.class))
            .withBean(EventTimePolicy.class, () -> mock(EventTimePolicy.class));

    @Test
    void 기본_비활성화이면_S3설정이_없어도_시작한다() {
        runner.run(context -> assertThat(context)
                .hasNotFailed()
                .doesNotHaveBean(EventRetentionDeleteJob.class)
                .doesNotHaveBean(S3PhotoDeletionService.class));
    }

    @Test
    void 활성화와_버킷_리전이_있으면_작업과_삭제기를_만든다() {
        runner.withPropertyValues(
                        "app.event.retention-delete.enabled=true",
                        "app.event.retention-delete.bucket=invite-images",
                        "app.event.retention-delete.region=ap-northeast-2")
                .run(context -> assertThat(context)
                        .hasNotFailed()
                        .hasSingleBean(EventRetentionDeleteJob.class)
                        .hasSingleBean(S3PhotoDeletionService.class));
    }

    @Test
    void S3_ENDPOINT가_없으면_AWS로_있으면_그_주소로_접속한다() {
        runner.withPropertyValues(
                        "app.event.retention-delete.enabled=true",
                        "app.event.retention-delete.bucket=invite-images",
                        "app.event.retention-delete.region=ap-northeast-2")
                .run(context -> assertThat(context.getBean(S3Client.class)
                                .serviceClientConfiguration()
                                .endpointOverride())
                        .isEmpty());
        runner.withPropertyValues(
                        "app.event.retention-delete.enabled=true",
                        "app.event.retention-delete.bucket=invite-images",
                        "app.event.retention-delete.region=ap-northeast-2",
                        "app.event.retention-delete.endpoint=https://test-s3.moimzip.kr")
                .run(context -> assertThat(context.getBean(S3Client.class)
                                .serviceClientConfiguration()
                                .endpointOverride())
                        .contains(URI.create("https://test-s3.moimzip.kr")));
    }

    @Test
    void 켜졌지만_버킷이_없으면_시작에_실패한다() {
        runner.withPropertyValues(
                        "app.event.retention-delete.enabled=true", "app.event.retention-delete.region=ap-northeast-2")
                .run(context -> assertThat(context).hasFailed());
    }
}
