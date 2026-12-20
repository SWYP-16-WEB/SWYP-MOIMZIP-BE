package com.swyp.invite.image.config;

import com.swyp.invite.image.service.S3Endpoint;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
class ImageUploadConfig {

    @Bean
    S3Presigner s3Presigner(
            @Value("${AWS_REGION:ap-northeast-2}") String region, @Value("${S3_ENDPOINT:}") String endpoint) {
        return S3Endpoint.presigner(region, endpoint).build();
    }

    @Bean
    S3Client photoS3Client(
            @Value("${AWS_REGION:ap-northeast-2}") String region, @Value("${S3_ENDPOINT:}") String endpoint) {
        return S3Endpoint.client(region, endpoint)
                .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(5)))
                .build();
    }
}
