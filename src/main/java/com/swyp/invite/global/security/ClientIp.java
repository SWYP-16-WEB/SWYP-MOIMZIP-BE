package com.swyp.invite.global.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

public final class ClientIp {

    private static final Pattern IP_LITERAL = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

    private ClientIp() {}

    public static String of(HttpServletRequest request) {
        List<String> values = Collections.list(request.getHeaders("CF-Connecting-IP"));
        if (values.size() == 1) {
            String value = values.getFirst().strip();
            if (IP_LITERAL.matcher(value).matches()) {
                return value;
            }
        }
        return request.getRemoteAddr();
    }
}
