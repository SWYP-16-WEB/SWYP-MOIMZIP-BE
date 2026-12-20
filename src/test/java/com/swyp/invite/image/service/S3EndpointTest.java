package com.swyp.invite.image.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3EndpointTest {

    private static final String KEY = "invitations/01234567-89ab-cdef-0123-456789abcdef.jpg";

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void S3_ENDPOINT가_없으면_AWS_주소_그대로다(String endpoint) {
        assertThat(S3Endpoint.photoUrl(endpoint, "invite-images", "ap-northeast-2", KEY))
                .isEqualTo("https://invite-images.s3.ap-northeast-2.amazonaws.com/" + KEY);
        try (S3Client client = S3Endpoint.client("ap-northeast-2", endpoint).build()) {
            assertThat(client.serviceClientConfiguration().endpointOverride()).isEmpty();
            assertThat(url(client)).isEqualTo("https://invite-images.s3.ap-northeast-2.amazonaws.com/" + KEY);
        }
        assertThat(presignedPut(endpoint)).startsWith("https://invite-images.s3.ap-northeast-2.amazonaws.com/" + KEY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://test-s3.moimzip.kr", "https://test-s3.moimzip.kr/"})
    void S3_ENDPOINT가_있으면_그_주소의_경로_방식이다(String endpoint) {
        assertThat(S3Endpoint.photoUrl(endpoint, "invite-images", "ap-northeast-2", KEY))
                .isEqualTo("https://test-s3.moimzip.kr/invite-images/" + KEY);
        try (S3Client client = S3Endpoint.client("ap-northeast-2", endpoint).build()) {
            assertThat(client.serviceClientConfiguration().endpointOverride())
                    .contains(URI.create("https://test-s3.moimzip.kr"));
            assertThat(url(client)).isEqualTo("https://test-s3.moimzip.kr/invite-images/" + KEY);
        }
        assertThat(presignedPut(endpoint)).startsWith("https://test-s3.moimzip.kr/invite-images/" + KEY + "?");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"https://test-s3.moimzip.kr", "http://localhost:9000"})
    void 사진_주소에서_업로드_키를_되찾는다(String endpoint) {
        assertThat(S3Endpoint.photoKey(S3Endpoint.photoUrl(endpoint, "invite-images", "ap-northeast-2", KEY)))
                .isEqualTo(KEY);
    }

    @Test
    void 업로드_키_모양이_아닌_주소는_경로를_키로_본다() {
        assertThat(S3Endpoint.photoKey("https://example.com/photos/a%20b+1.png"))
                .isEqualTo("photos/a b+1.png");
        assertThat(S3Endpoint.photoKey(null)).isNull();
    }

    private static String url(S3Client client) {
        return client.utilities()
                .getUrl(request -> request.bucket("invite-images").key(KEY))
                .toString();
    }

    private static String presignedPut(String endpoint) {
        try (S3Presigner presigner = S3Endpoint.presigner("ap-northeast-2", endpoint)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("key", "secret")))
                .build()) {
            return presigner
                    .presignPutObject(request -> request.signatureDuration(Duration.ofMinutes(5))
                            .putObjectRequest(object ->
                                    object.bucket("invite-images").key(KEY).contentType("image/jpeg")))
                    .url()
                    .toString();
        }
    }
}
