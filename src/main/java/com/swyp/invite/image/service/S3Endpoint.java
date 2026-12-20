package com.swyp.invite.image.service;

import java.net.URI;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

public final class S3Endpoint {

    private S3Endpoint() {}

    public static URI parse(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return null;
        }
        return URI.create(endpoint.strip().replaceAll("/+$", ""));
    }

    public static S3ClientBuilder client(String region, String endpoint) {
        S3ClientBuilder builder = S3Client.builder().region(Region.of(region));
        URI uri = parse(endpoint);
        if (uri != null) {
            builder.endpointOverride(uri).forcePathStyle(true);
        }
        return builder;
    }

    public static S3Presigner.Builder presigner(String region, String endpoint) {
        S3Presigner.Builder builder = S3Presigner.builder().region(Region.of(region));
        URI uri = parse(endpoint);
        if (uri != null) {
            builder.endpointOverride(uri)
                    .serviceConfiguration(S3Configuration.builder()
                            .pathStyleAccessEnabled(true)
                            .build());
        }
        return builder;
    }

    public static String photoUrl(String endpoint, String bucket, String region, String key) {
        URI uri = parse(endpoint);
        if (uri == null) {
            return "https://" + bucket + ".s3." + region + ".amazonaws.com/" + key;
        }
        return uri + "/" + bucket + "/" + key;
    }

    public static String photoKey(String photoUrl) {
        if (photoUrl == null) {
            return null;
        }
        String path = URI.create(photoUrl).getPath();
        int key = path.lastIndexOf("/invitations/");
        if (key >= 0) {
            return path.substring(key + 1);
        }
        return path.startsWith("/") ? path.substring(1) : path;
    }
}
