package com.swyp.invite.global.security;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ClientIp {

    private static final String OCTET = "(?:25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])";
    private static final Pattern IPV4 = Pattern.compile(OCTET + "(?:\\." + OCTET + "){3}");
    private static final Pattern IPV6_CHARACTERS = Pattern.compile("(?=.*:)[0-9A-Fa-f:][0-9A-Fa-f:.]{1,44}");

    private final byte[] proxySecret;

    public ClientIp(@Value("${PROXY_SECRET:}") String proxySecret) {
        this.proxySecret = proxySecret.strip().getBytes(StandardCharsets.UTF_8);
        if (!limitEnabled()) {
            log.warn("PROXY_SECRET이 비어 있어 IP 단위 요청 제한을 적용하지 않습니다");
        }
    }

    public boolean limitEnabled() {
        return proxySecret.length > 0;
    }

    public String of(HttpServletRequest request) {
        return forwardedByProxy(request)
                .or(() -> singleIp(request, "CF-Connecting-IP"))
                .orElseGet(request::getRemoteAddr);
    }

    private Optional<String> forwardedByProxy(HttpServletRequest request) {
        return limitEnabled()
                ? singleHeader(request, "X-Moimzip-Proxy-Secret")
                        .filter(value -> MessageDigest.isEqual(proxySecret, value.getBytes(StandardCharsets.UTF_8)))
                        .flatMap(ignored -> singleIp(request, "X-Moimzip-Client-IP"))
                : Optional.empty();
    }

    private static Optional<String> singleIp(HttpServletRequest request, String name) {
        return singleHeader(request, name).map(String::strip).filter(ClientIp::isIp);
    }

    private static Optional<String> singleHeader(HttpServletRequest request, String name) {
        List<String> values = Collections.list(request.getHeaders(name));
        return values.size() == 1 ? Optional.of(values.getFirst()) : Optional.empty();
    }

    private static boolean isIp(String value) {
        if (IPV4.matcher(value).matches()) {
            return true;
        }
        if (!IPV6_CHARACTERS.matcher(value).matches()) {
            return false;
        }
        try {
            InetAddress.getByName(value);
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
