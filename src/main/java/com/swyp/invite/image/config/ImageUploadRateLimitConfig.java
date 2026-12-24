package com.swyp.invite.image.config;

import com.swyp.invite.global.TimeConfig;
import com.swyp.invite.global.security.ClientIp;
import com.swyp.invite.image.service.ImageUploadRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@Import({TimeConfig.class, ClientIp.class, ImageUploadRateLimiter.class})
@RequiredArgsConstructor
public class ImageUploadRateLimitConfig implements WebMvcConfigurer {
    private final ImageUploadRateLimiter limiter;
    private final ClientIp clientIps;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
                    @Override
                    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                        if ("POST".equals(request.getMethod()) && clientIps.limitEnabled()) {
                            limiter.acquire(clientIps.of(request));
                        }
                        return true;
                    }
                })
                .addPathPatterns("/api/v1/images");
    }
}
