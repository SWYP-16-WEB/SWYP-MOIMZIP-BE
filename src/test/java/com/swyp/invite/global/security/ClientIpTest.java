package com.swyp.invite.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;

@ExtendWith(OutputCaptureExtension.class)
class ClientIpTest {

    private static final String PROXY = "127.0.0.1";
    private static final String CF_IP = "203.0.113.7";
    private static final String USER_IP = "198.51.100.20";
    private static final String SECRET = "test-secret";
    private static final String IP_HEADER = "X-Moimzip-Client-IP";
    private static final String SECRET_HEADER = "X-Moimzip-Proxy-Secret";

    private final ClientIp clientIps = new ClientIp(SECRET);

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

        assertThat(clientIps.of(request)).isEqualTo(expected);
    }

    @Test
    void 같은_헤더가_두_번_오면_믿지_않는다() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(PROXY);
        request.addHeader("CF-Connecting-IP", "203.0.113.7");
        request.addHeader("CF-Connecting-IP", "198.51.100.9");

        assertThat(clientIps.of(request)).isEqualTo(PROXY);
    }

    @ParameterizedTest
    @ValueSource(strings = {USER_IP, "2001:db8::7", "::1", "::ffff:198.51.100.20"})
    void 시크릿이_맞으면_프록시가_보낸_사용자_IP를_쓴다(String ip) {
        assertThat(clientIps.of(proxied(List.of(SECRET), List.of(ip)))).isEqualTo(ip);
    }

    @Test
    void 설정한_시크릿의_앞뒤_공백은_무시한다() {
        assertThat(new ClientIp(" " + SECRET + "\n").of(proxied(List.of(SECRET), List.of(USER_IP))))
                .isEqualTo(USER_IP);
    }

    static Stream<List<String>> untrustedSecrets() {
        return Stream.of(
                List.of(),
                List.of(""),
                List.of("wrong"),
                List.of(SECRET + "x"),
                List.of(SECRET, SECRET),
                List.of(SECRET, "wrong"));
    }

    @ParameterizedTest
    @MethodSource("untrustedSecrets")
    void 시크릿이_없거나_틀리거나_둘_이상이면_꾸민_IP를_무시한다(List<String> secrets) {
        assertThat(clientIps.of(proxied(secrets, List.of(USER_IP)))).isEqualTo(CF_IP);
    }

    static Stream<List<String>> invalidIps() {
        return Stream.of(
                List.of(),
                List.of(""),
                List.of("evil.example"),
                List.of("dead.beef"),
                List.of("localhost"),
                List.of("1"),
                List.of("999.1.1.1"),
                List.of("1.2.3"),
                List.of("1.2.3.4.5"),
                List.of("1:2"),
                List.of(":::"),
                List.of(".:1"),
                List.of("[2001:db8::7]"),
                List.of("fe80::1%eth0"),
                List.of(USER_IP + ", " + CF_IP),
                List.of(USER_IP, USER_IP));
    }

    @ParameterizedTest
    @MethodSource("invalidIps")
    void 시크릿이_맞아도_유효한_IP_하나가_아니면_무시한다(List<String> ips) {
        assertThat(clientIps.of(proxied(List.of(SECRET), ips))).isEqualTo(CF_IP);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", " \t\n"})
    void 시크릿_설정이_비면_제한을_끄고_꾸민_IP도_믿지_않으며_WARN을_한_번_남긴다(String blank, CapturedOutput output) {
        ClientIp disabled = new ClientIp(blank);

        assertThat(disabled.limitEnabled()).isFalse();
        assertThat(disabled.of(proxied(List.of(""), List.of(USER_IP)))).isEqualTo(CF_IP);
        assertThat(disabled.of(proxied(List.of(blank), List.of(USER_IP)))).isEqualTo(CF_IP);
        assertThat(output.getAll()).containsOnlyOnce("PROXY_SECRET").contains("WARN");
    }

    @Test
    void 시크릿과_헤더_값은_로그와_toString에_남지_않는다(CapturedOutput output) {
        ClientIp enabled = new ClientIp(SECRET);
        enabled.of(proxied(List.of("wrong-secret"), List.of("evil.example")));

        assertThat(enabled.limitEnabled()).isTrue();
        assertThat(enabled.toString()).doesNotContain(SECRET);
        assertThat(output.getAll()).doesNotContain(SECRET, "wrong-secret", "evil.example", "PROXY_SECRET");
    }

    private static MockHttpServletRequest proxied(List<String> secrets, List<String> ips) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(PROXY);
        request.addHeader("CF-Connecting-IP", CF_IP);
        secrets.forEach(secret -> request.addHeader(SECRET_HEADER, secret));
        ips.forEach(ip -> request.addHeader(IP_HEADER, ip));
        return request;
    }
}
