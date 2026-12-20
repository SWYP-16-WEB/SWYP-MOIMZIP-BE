package com.swyp.invite.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTest {

    private static final String PROXY = "127.0.0.1";

    static Stream<Arguments> cases() {
        return Stream.of(
                Arguments.of("헤더 없음", Map.of(), PROXY),
                Arguments.of("CF-Connecting-IP IPv4", Map.of("CF-Connecting-IP", "203.0.113.7"), "203.0.113.7"),
                Arguments.of("CF-Connecting-IP IPv6", Map.of("CF-Connecting-IP", "2001:db8::7"), "2001:db8::7"),
                Arguments.of("CF-Connecting-IP 앞뒤 공백", Map.of("CF-Connecting-IP", " 203.0.113.7 "), "203.0.113.7"),
                Arguments.of("CF-Connecting-IP 빈 값", Map.of("CF-Connecting-IP", ""), PROXY),
                Arguments.of("CF-Connecting-IP 주소가 아닌 값", Map.of("CF-Connecting-IP", "evil.example"), PROXY),
                Arguments.of("CF-Connecting-IP 여러 주소", Map.of("CF-Connecting-IP", "203.0.113.7, 198.51.100.9"), PROXY),
                Arguments.of("X-Forwarded-For만 있음", Map.of("X-Forwarded-For", "198.51.100.9"), PROXY),
                Arguments.of("X-Real-IP만 있음", Map.of("X-Real-IP", "198.51.100.9"), PROXY),
                Arguments.of("X-Vercel-Forwarded-For만 있음", Map.of("X-Vercel-Forwarded-For", "198.51.100.9"), PROXY),
                Arguments.of(
                        "CF-Connecting-IP와 위조한 X-Forwarded-For",
                        Map.of("CF-Connecting-IP", "203.0.113.7", "X-Forwarded-For", "198.51.100.9"),
                        "203.0.113.7"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void 헤더_조합별로_제한_키를_정한다(String name, Map<String, String> headers, String expected) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(PROXY);
        headers.forEach(request::addHeader);

        assertThat(ClientIp.of(request)).isEqualTo(expected);
    }

    @Test
    void 같은_헤더가_두_번_오면_믿지_않는다() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(PROXY);
        request.addHeader("CF-Connecting-IP", "203.0.113.7");
        request.addHeader("CF-Connecting-IP", "198.51.100.9");

        assertThat(ClientIp.of(request)).isEqualTo(PROXY);
    }
}
